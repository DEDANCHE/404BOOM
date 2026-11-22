package com.dedanche.sp404companion.core.audio

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.tanh
import kotlin.random.Random

private fun Float.bounded(fallback: Float, min: Float, max: Float): Float =
    (if (isFinite()) this else fallback).coerceIn(min, max)

enum class Sfx2Genre(val shortLabel: String, val label: String) {
    ANY("ANY", "Any Dry SFX"),
    CLASSIC_FX("CLASSIC", "Classic Dry FX"),
    ARCADE_RETRO("ARCADE", "Arcade / Retro"),
    DUB_STREET("STREET", "Street Sirens"),
    SOUND_SYSTEM("HEAVY", "Heavy Sound System"),
    LOFI_VINYL("WARM", "Warm Dry Tone"),
    CINEMATIC_FX("WIDE", "Wide / Long Tails"),
    HORROR_DARK("DEEP", "Deep / Dark Pitch"),
    CARTOON_ARCADE("HIGH", "High / Cartoon")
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
    val spaceMix: Float = 0f,
    val drive: Float = 0f,
    val driveCharacter: DriveCharacter = DriveCharacter.CLEAN,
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
        spaceMix = 0f,
        drive = 0f,
        driveCharacter = DriveCharacter.CLEAN,
        vintageMode = VintageMode.CLEAN_16BIT,
        level = level.bounded(0.88f, 0f, 1f),
        seed = if (seed == 0) 4042 else seed
    )
}

/**
 * [SFX] 100% Dry Lasers, Emergency Sirens, Alarms & Formant-Synthesized Animal Vocals Engine.
 * Zero echo, zero reverb, zero post-FX — pure SP-404 ready dry one-shots with PolyBLEP
 * anti-aliasing and LF-model glottal formant synthesis.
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
        val durScale = when (g) {
            Sfx2Genre.CINEMATIC_FX, Sfx2Genre.HORROR_DARK -> 1.18f
            Sfx2Genre.SOUND_SYSTEM -> 1.10f
            Sfx2Genre.ARCADE_RETRO, Sfx2Genre.CARTOON_ARCADE -> 0.86f
            else -> 1.0f
        }
        val pitchScale = when (g) {
            Sfx2Genre.HORROR_DARK -> 0.80f
            Sfx2Genre.CARTOON_ARCADE -> 1.20f
            Sfx2Genre.CINEMATIC_FX -> 0.94f
            Sfx2Genre.DUB_STREET -> 0.96f
            Sfx2Genre.SOUND_SYSTEM -> 0.90f
            else -> 1.0f
        }
        val formantGenreScale = when (g) {
            Sfx2Genre.HORROR_DARK -> 0.86f
            Sfx2Genre.CARTOON_ARCADE -> 1.16f
            Sfx2Genre.LOFI_VINYL -> 0.92f
            else -> 1.0f
        }
        val brightScale = when (g) {
            Sfx2Genre.LOFI_VINYL -> 0.78f
            Sfx2Genre.HORROR_DARK -> 0.82f
            Sfx2Genre.ARCADE_RETRO, Sfx2Genre.CARTOON_ARCADE -> 1.12f
            else -> 1.0f
        }
        val modScale = when (g) {
            Sfx2Genre.ARCADE_RETRO, Sfx2Genre.CARTOON_ARCADE -> 1.18f
            Sfx2Genre.HORROR_DARK, Sfx2Genre.CINEMATIC_FX -> 0.86f
            else -> 1.0f
        }
        fun r(min: Float, max: Float): Float = min + random.nextFloat() * (max - min)

        val base = when (voice) {
            Sfx2Voice.LAZER_PEW -> Sfx2Patch(
                voice = voice,
                baseHz = r(240f, 360f),
                modRateHz = r(6.0f, 14.0f),
                modDepth = r(0.55f, 1.05f),
                durationMs = r(260f, 410f) * durScale,
                formantShift = r(0.90f, 1.20f),
                brightness = r(0.72f, 0.96f),
                resonanceQ = r(3.2f, 5.8f),
                seed = seed
            )
            Sfx2Voice.LAZER_PLASMA -> Sfx2Patch(
                voice = voice,
                baseHz = r(190f, 310f),
                modRateHz = r(18.0f, 34.0f),
                modDepth = r(0.75f, 1.25f),
                durationMs = r(320f, 520f) * durScale,
                formantShift = r(0.85f, 1.25f),
                brightness = r(0.75f, 0.98f),
                resonanceQ = r(3.0f, 5.4f),
                seed = seed
            )
            Sfx2Voice.POLICE_WAIL -> Sfx2Patch(
                voice = voice,
                baseHz = r(620f, 740f),
                modRateHz = r(0.95f, 1.45f),
                modDepth = r(0.85f, 1.15f),
                durationMs = r(1100f, 1500f) * durScale,
                formantShift = r(0.92f, 1.12f),
                brightness = r(0.65f, 0.88f),
                resonanceQ = r(2.0f, 3.4f),
                seed = seed
            )
            Sfx2Voice.POLICE_HILO -> Sfx2Patch(
                voice = voice,
                baseHz = r(560f, 690f),
                modRateHz = r(1.8f, 2.4f),
                modDepth = r(0.70f, 0.95f),
                durationMs = r(1020f, 1400f) * durScale,
                formantShift = r(0.92f, 1.12f),
                brightness = r(0.68f, 0.90f),
                resonanceQ = r(2.2f, 3.6f),
                seed = seed
            )
            Sfx2Voice.AMBULANCE_EU -> Sfx2Patch(
                voice = voice,
                baseHz = r(425f, 465f),
                modRateHz = r(1.45f, 1.95f),
                modDepth = r(0.80f, 1.05f),
                durationMs = r(1080f, 1460f) * durScale,
                formantShift = r(0.92f, 1.10f),
                brightness = r(0.62f, 0.84f),
                resonanceQ = r(2.4f, 3.8f),
                seed = seed
            )
            Sfx2Voice.AMBULANCE_YELP -> Sfx2Patch(
                voice = voice,
                baseHz = r(680f, 790f),
                modRateHz = r(3.4f, 4.8f),
                modDepth = r(0.85f, 1.15f),
                durationMs = r(960f, 1340f) * durScale,
                formantShift = r(0.94f, 1.14f),
                brightness = r(0.70f, 0.92f),
                resonanceQ = r(2.2f, 3.6f),
                seed = seed
            )
            Sfx2Voice.FIRETRUCK_Q2B -> Sfx2Patch(
                voice = voice,
                baseHz = r(230f, 310f),
                modRateHz = r(0.75f, 1.15f),
                modDepth = r(0.90f, 1.25f),
                durationMs = r(1200f, 1680f) * durScale,
                formantShift = r(0.88f, 1.10f),
                brightness = r(0.66f, 0.88f),
                resonanceQ = r(2.0f, 3.5f),
                seed = seed
            )
            Sfx2Voice.FIRETRUCK_HORN -> Sfx2Patch(
                voice = voice,
                baseHz = r(215f, 275f),
                modRateHz = r(2.0f, 4.5f),
                modDepth = r(0.30f, 0.60f),
                durationMs = r(820f, 1200f) * durScale,
                formantShift = r(0.90f, 1.12f),
                brightness = r(0.72f, 0.94f),
                resonanceQ = r(2.0f, 3.2f),
                seed = seed
            )
            Sfx2Voice.ALARM_KLAXON -> Sfx2Patch(
                voice = voice,
                baseHz = r(360f, 450f),
                modRateHz = r(2.1f, 2.9f),
                modDepth = r(0.65f, 1.00f),
                durationMs = r(900f, 1250f) * durScale,
                formantShift = r(0.90f, 1.15f),
                brightness = r(0.76f, 0.96f),
                resonanceQ = r(2.8f, 4.6f),
                seed = seed
            )
            Sfx2Voice.ALARM_BEEP -> Sfx2Patch(
                voice = voice,
                baseHz = r(2550f, 3100f),
                modRateHz = r(5.2f, 7.6f),
                modDepth = r(0.45f, 0.85f),
                durationMs = r(760f, 1080f) * durScale,
                formantShift = r(0.95f, 1.12f),
                brightness = r(0.80f, 0.98f),
                resonanceQ = r(2.4f, 4.2f),
                seed = seed
            )
            Sfx2Voice.ANIMAL_COW -> Sfx2Patch(
                voice = voice,
                baseHz = r(105f, 134f),
                modRateHz = r(3.8f, 5.4f),
                modDepth = r(0.55f, 0.85f),
                durationMs = r(920f, 1280f) * durScale,
                formantShift = r(0.92f, 1.08f),
                brightness = r(0.52f, 0.72f),
                resonanceQ = r(4.2f, 6.2f),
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
                resonanceQ = r(4.5f, 6.6f),
                seed = seed
            )
            Sfx2Voice.ANIMAL_WOLF -> Sfx2Patch(
                voice = voice,
                baseHz = r(275f, 345f),
                modRateHz = r(4.5f, 6.2f),
                modDepth = r(0.70f, 1.00f),
                durationMs = r(1150f, 1580f) * durScale,
                formantShift = r(0.90f, 1.10f),
                brightness = r(0.54f, 0.76f),
                resonanceQ = r(4.6f, 6.6f),
                seed = seed
            )
            Sfx2Voice.ANIMAL_DOG -> Sfx2Patch(
                voice = voice,
                baseHz = r(148f, 205f),
                modRateHz = r(4.2f, 6.0f),
                modDepth = r(0.70f, 1.05f),
                durationMs = r(520f, 700f) * durScale,
                formantShift = r(0.90f, 1.12f),
                brightness = r(0.60f, 0.80f),
                resonanceQ = r(3.6f, 5.2f),
                seed = seed
            )
            Sfx2Voice.ANIMAL_CAT -> Sfx2Patch(
                voice = voice,
                baseHz = r(430f, 540f),
                modRateHz = r(5.0f, 7.2f),
                modDepth = r(0.65f, 0.95f),
                durationMs = r(620f, 880f) * durScale,
                formantShift = r(0.94f, 1.12f),
                brightness = r(0.66f, 0.86f),
                resonanceQ = r(4.6f, 6.8f),
                seed = seed
            )
            Sfx2Voice.ANIMAL_ELEPHANT -> Sfx2Patch(
                voice = voice,
                baseHz = r(285f, 365f),
                modRateHz = r(24.0f, 36.0f),
                modDepth = r(0.75f, 1.15f),
                durationMs = r(880f, 1240f) * durScale,
                formantShift = r(0.90f, 1.12f),
                brightness = r(0.74f, 0.94f),
                resonanceQ = r(3.6f, 5.4f),
                seed = seed
            )
        }
        return base.copy(
            baseHz = base.baseHz * pitchScale,
            modRateHz = base.modRateHz * modScale,
            formantShift = base.formantShift * formantGenreScale,
            brightness = (base.brightness * brightScale).coerceIn(0.15f, 1f)
        ).validated()
    }

    fun generateRandomSfx2Kit(
        genre: Sfx2Genre = Sfx2Genre.ANY,
        random: Random = Random.Default,
        activePadIndices: Set<Int> = Sub808KitGenerator.ALL_PADS,
        checkCancelled: () -> Unit = {}
    ): Pair<Sfx2Genre, List<KitPad>> {
        val resolved = resolveGenre(genre, random)
        val voices = Sfx2Voice.entries
        val pads = List(16) { idx ->
            checkCancelled()
            val voice = voices[idx]
            val patch = randomPatch(voice, resolved, random)
            val pcm = if (idx in activePadIndices) render(patch, velocity = 127, checkCancelled = checkCancelled) else ShortArray(0)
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
        private val tailSec = 0.035
        private val length = ((bodySec + tailSec) * SAMPLE_RATE).toInt().coerceIn(SAMPLE_RATE / 8, SAMPLE_RATE * 5)
        private val pcm = ShortArray(length)

        private val baseHz = patch.baseHz.toDouble()
        private val modRate = patch.modRateHz.toDouble()
        private val modDepth = patch.modDepth.toDouble()
        private val fShift = patch.formantShift.toDouble()
        private val bright = patch.brightness.toDouble()
        private val qBase = patch.resonanceQ.toDouble()
        private val variantBits = patch.seed and 3

        private var oscPhase = 0.0
        private var oscPhase2 = 0.0
        private var oscPhase3 = 0.0
        private var modPhase = 0.0
        private var subPhase = 0.0
        private var lfoPhase = 0.0
        private var slewHz = baseHz
        private var noiseLp = 0.0
        private var breathLp = 0.0
        private var jitterState = 0.0
        private var flutterState = 0.0
        private var lastStepIdx = -1
        private var valveClickEnv = 0.0

        private val f1 = ResonantSvf(500.0, qBase, renderRate)
        private val f2 = ResonantSvf(1300.0, qBase * 1.15, renderRate)
        private val f3 = ResonantSvf(2400.0, qBase * 1.25, renderRate)
        private val hornBpf = ResonantSvf((1250.0 * fShift).coerceIn(400.0, 5000.0), (1.8 + qBase * 0.25).coerceIn(1.2, 5.0), renderRate)
        private val hornPresenceBpf = ResonantSvf((2750.0 * fShift).coerceIn(1200.0, 6200.0), 2.1, renderRate)
        private val toneLpf = ResonantSvf((2600.0 + bright * 10500.0).coerceIn(1000.0, 16500.0), 0.82, renderRate)
        private val hpf = ResonantSvf(70.0, 0.72, renderRate)

        private val postChain = PostChainProcessor(
            drive = 0.0,
            driveCharacter = DriveCharacter.CLEAN,
            vintageMode = VintageMode.CLEAN_16BIT,
            filterType = patch.filter,
            sampleRate = SAMPLE_RATE,
            oversample = oversample,
            subProtect = false,
            subCutoffHz = 70.0,
            dcCutoffHz = 18.0,
            applyVintageQuantize = false
        )

        fun execute(): ShortArray {
            val totalTicks = length * oversample
            val releaseSamples = (length * 0.07).coerceIn(SAMPLE_RATE * 0.012, SAMPLE_RATE * 0.05)
            for (i in 0 until totalTicks) {
                if ((i and 1023) == 0) checked()
                val t = i * dt
                val u = (t / bodySec).coerceIn(0.0, 1.0)
                val white = random.nextSignedDouble()
                val raw = if (t < bodySec) synthesizeSample(i, t, u, white) else 0.0
                val shaped = hpf.processHighPass(toneLpf.process(raw))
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
            Sfx2Voice.LAZER_PEW -> stepLazerPew(tick, t, u, white)
            Sfx2Voice.LAZER_PLASMA -> stepLazerPlasma(tick, t, u, white)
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
            return if (next >= TWO_PI) next - TWO_PI * floor(next / TWO_PI) else next
        }

        private fun polyBlep(phaseNorm: Double, dtNorm: Double): Double = when {
            phaseNorm < dtNorm -> {
                val x = phaseNorm / dtNorm
                x + x - x * x - 1.0
            }
            phaseNorm > 1.0 - dtNorm -> {
                val x = (phaseNorm - 1.0) / dtNorm
                x * x + x + x + 1.0
            }
            else -> 0.0
        }

        private fun polyBlepSaw(phase: Double, hz: Double): Double {
            val p = phase / TWO_PI
            val dtNorm = (hz * dt).coerceIn(1e-6, 0.25)
            return (2.0 * p - 1.0) - polyBlep(p, dtNorm)
        }

        private fun polyBlepPulse(phase: Double, hz: Double, duty: Double = 0.5): Double {
            val p = phase / TWO_PI
            val dtNorm = (hz * dt).coerceIn(1e-6, 0.25)
            val raw = if (p < duty) 1.0 else -1.0
            val p2 = if (p >= duty) p - duty else p - duty + 1.0
            return raw + polyBlep(p, dtNorm) - polyBlep(p2, dtNorm)
        }

        private fun glottalWave(phase: Double, hz: Double, warmth: Double): Double {
            // LF-inspired glottal pulse derivative: smooth opening, crisp closure impulse, PolyBLEP anti-aliased component
            val p = phase / TWO_PI
            val openQuotient = 0.44 + 0.14 * warmth
            val pulse = if (p < openQuotient) {
                val x = p / openQuotient
                sin(PI * x) * (0.45 + 0.55 * x)
            } else {
                val r = (p - openQuotient) / (1.0 - openQuotient)
                -0.38 * exp(-r * (4.5 - 1.5 * warmth))
            }
            val saw = -polyBlepSaw(phase, hz)
            return pulse * (0.76 + 0.16 * warmth) + saw * (0.24 - 0.12 * warmth)
        }

        private fun smoothGate(u: Double, atk: Double = 0.03, rel: Double = 0.08): Double {
            val a = if (u < atk) 0.5 * (1.0 - cos(PI * (u / atk))) else 1.0
            val r = if (u > 1.0 - rel) 0.5 * (1.0 - cos(PI * ((1.0 - u) / rel).coerceIn(0.0, 1.0))) else 1.0
            return a * r
        }

        private fun stepLazerPew(tick: Int, t: Double, u: Double, white: Double): Double {
            // Crisp dry Sci-Fi blaster pew: exponential pitch dive + FM metallic chirp + smooth sub punch
            val startHz = (baseHz * (12.5 + 4.5 * modDepth)).coerceIn(2200.0, 7600.0)
            val endHz = (baseHz * 0.34).coerceIn(60.0, 240.0)
            val instHz = endHz + (startHz - endHz) * exp(-u * (5.6 + 2.6 * modDepth))
            oscPhase = advancePhase(oscPhase, instHz)
            val chirpRatio = (if (variantBits == 0) 2.71 else 3.14) * (0.75 + 0.025 * modRate).coerceIn(0.75, 1.85)
            modPhase = advancePhase(modPhase, instHz * chirpRatio)
            val subHz = 55.0 + 135.0 * exp(-t / 0.011)
            subPhase = advancePhase(subPhase, subHz)
            val fm = sin(modPhase) * (0.58 + 0.28 * bright) * exp(-u * 4.8)
            val core = sin(oscPhase + fm) * 0.62 + polyBlepSaw(oscPhase, instHz) * 0.38
            if ((tick and 7) == 0) {
                f2.setCutoff((instHz * 1.45 * fShift).coerceIn(320.0, 9500.0))
            }
            val resSweep = f2.processBandPass(core)
            val subPunch = if (t < 0.080) sin(subPhase) * exp(-t / 0.0085) * 0.42 else 0.0
            val zapSnap = if (t < 0.024) white * exp(-t / 0.0024) * 0.50 else 0.0
            val env = exp(-u * 3.1) * smoothGate(u, 0.003, 0.07)
            return (resSweep * 0.58 + core * 0.62 + subPunch + zapSnap) * env * 0.88
        }

        private fun stepLazerPlasma(tick: Int, t: Double, u: Double, white: Double): Double {
            // 100% dry zero-delay Sci-Fi Plasma / Arcade Phaser: chirp FM + ring-mod + sweeping resonant SVF
            val sweepHz = (baseHz * 0.62) + (baseHz * 9.2) * exp(-u * 3.4)
            lfoPhase = advancePhase(lfoPhase, modRate * (1.35 - 0.55 * u))
            val chirp = 1.0 + 0.48 * modDepth * sin(lfoPhase)
            val instHz = (sweepHz * chirp).coerceIn(80.0, 7600.0)
            oscPhase = advancePhase(oscPhase, instHz)
            oscPhase2 = advancePhase(oscPhase2, instHz * 1.503)
            val ring = sin(oscPhase) * sin(oscPhase2)
            val raw = tanh((sin(oscPhase) * 1.25 + polyBlepSaw(oscPhase2, instHz * 1.503) * 0.65 + ring * 1.05) * (1.2 + bright))
            if ((tick and 7) == 0) {
                f2.setCutoff((450.0 + 4800.0 * exp(-u * 2.4) * fShift).coerceIn(350.0, 9200.0))
            }
            val resonant = f2.processBandPass(raw)
            val zap = if (t < 0.018) white * exp(-t / 0.0038) * 0.44 else 0.0
            val env = exp(-u * 2.1) * smoothGate(u, 0.004, 0.09)
            return (raw * 0.52 + resonant * 0.62 + hornPresenceBpf.processBandPass(raw) * 0.30 + zap) * env * 0.82
        }

        private fun stepPoliceWail(t: Double, u: Double, white: Double): Double {
            // Dry US Whelen/Federal Police Wail: asymmetric faster rise / smoother fall + PolyBLEP horn
            lfoPhase = advancePhase(lfoPhase, modRate)
            val norm = lfoPhase / TWO_PI
            val sweep = if (norm < 0.42) {
                0.5 - 0.5 * cos(PI * (norm / 0.42))
            } else {
                0.5 + 0.5 * cos(PI * ((norm - 0.42) / 0.58))
            }
            val instHz = (baseHz * (0.94 + (1.12 + 0.35 * modDepth) * sweep)).coerceIn(320.0, 2500.0)
            oscPhase = advancePhase(oscPhase, instHz)
            val saw = polyBlepSaw(oscPhase, instHz)
            val sq = polyBlepPulse(oscPhase, instHz, 0.5)
            val horn = tanh((sin(oscPhase) * 0.52 + saw * 0.46 + sq * 0.32) * 1.65)
            val body = hornBpf.processBandPass(horn) * 0.68 + hornPresenceBpf.processBandPass(horn) * 0.36 + horn * 0.32 + white * 0.012
            return body * smoothGate(u, 0.035, 0.10) * 0.74
        }

        private fun stepPoliceHiLo(t: Double, u: Double): Double {
            // Dry European Martin-Horn Police Hi-Lo: 4th (1.335x) or French 3rd (1.26x) + PolyBLEP brass
            val stepIdx = (t * modRate * 2.0).toInt() and 1
            if (stepIdx != lastStepIdx) {
                lastStepIdx = stepIdx
                valveClickEnv = 1.0
            }
            valveClickEnv *= exp(-dt / 0.0045)
            val baseRatio = if ((variantBits and 1) == 0) 1.335 else 1.260
            val ratio = 1.0 + (baseRatio - 1.0) * (0.65 + 0.42 * modDepth)
            val targetHz = if (stepIdx == 0) baseHz else baseHz * ratio
            slewHz += (targetHz - slewHz) * (1.0 - exp(-dt / 0.006))
            oscPhase = advancePhase(oscPhase, slewHz)
            oscPhase2 = advancePhase(oscPhase2, slewHz * 2.002)
            val sq = polyBlepPulse(oscPhase, slewHz, 0.47)
            val saw = polyBlepSaw(oscPhase, slewHz)
            val horn = tanh((sq * 0.50 + saw * 0.46 + sin(oscPhase) * 0.34 + sin(oscPhase2) * 0.24) * 1.58)
            val nasal = hornBpf.processBandPass(horn) * 0.74 + hornPresenceBpf.processBandPass(horn) * 0.34 + horn * 0.28
            return (nasal + valveClickEnv * 0.05 * sin(oscPhase * 3.0)) * smoothGate(u, 0.02, 0.08) * 0.74
        }

        private fun stepAmbulanceEu(t: Double, u: Double, white: Double): Double {
            // Dry French/EU SAMU 3-beat pin-pon-pin with PolyBLEP nasal reed & air valve puff
            val stepIdx = ((t * modRate * 2.0).toInt()) % 3
            if (stepIdx != lastStepIdx) {
                lastStepIdx = stepIdx
                valveClickEnv = 1.0
            }
            valveClickEnv *= exp(-dt / 0.008)
            val targetHz = if (stepIdx == 1) baseHz * (1.0 + 0.498 * (0.65 + 0.38 * modDepth)) else baseHz
            slewHz += (targetHz - slewHz) * (1.0 - exp(-dt / 0.008))
            oscPhase = advancePhase(oscPhase, slewHz)
            oscPhase2 = advancePhase(oscPhase2, slewHz * 2.005)
            val pulse = polyBlepPulse(oscPhase, slewHz, 0.43)
            val reed = tanh((sin(oscPhase) * 0.58 + sin(oscPhase2) * 0.44 + pulse * 0.54) * 1.48)
            val air = white * (0.020 + 0.07 * valveClickEnv)
            val body = hornBpf.processBandPass(reed + air) * 0.76 + hornPresenceBpf.processBandPass(reed) * 0.32 + reed * 0.30
            return body * smoothGate(u, 0.025, 0.09) * 0.74
        }

        private fun stepAmbulanceYelp(t: Double, u: Double): Double {
            // Dry high-urgency US Ambulance Yelp with PolyBLEP sawtooth megaphone projection
            lfoPhase = advancePhase(lfoPhase, modRate * 1.08)
            val norm = lfoPhase / TWO_PI
            val tri = if (norm < 0.45) norm / 0.45 else (1.0 - norm) / 0.55
            val instHz = (baseHz * (0.94 + (1.12 + 0.34 * modDepth) * tri)).coerceIn(380.0, 2700.0)
            oscPhase = advancePhase(oscPhase, instHz)
            val saw = polyBlepSaw(oscPhase, instHz)
            val horn = tanh((sin(oscPhase) * 0.46 + saw * 0.68) * 1.78)
            return (hornBpf.processBandPass(horn) * 0.70 + hornPresenceBpf.processBandPass(horn) * 0.40 + horn * 0.32) * smoothGate(u, 0.02, 0.09) * 0.74
        }

        private fun stepFiretruckQ2B(t: Double, u: Double, white: Double): Double {
            // Dry Federal Q2B mechanical rotor siren: 4-harmonic rotor series + turbine air intake roar
            val spinPeak = (0.54 / (modRate / 0.95).coerceIn(0.65, 1.65)).coerceIn(0.28, 0.72)
            val spinCurve = if (u < spinPeak) {
                (u / spinPeak).pow(1.40)
            } else {
                val d = (u - spinPeak) / (1.0 - spinPeak)
                (1.0 - 0.54 * d * d).coerceAtLeast(0.32)
            }
            val instHz = (baseHz * (0.82 + (2.75 + 0.95 * modDepth) * spinCurve)).coerceIn(135.0, 1850.0)
            oscPhase = advancePhase(oscPhase, instHz)
            oscPhase2 = advancePhase(oscPhase2, instHz * 2.0)
            oscPhase3 = advancePhase(oscPhase3, instHz * 3.008)
            modPhase = advancePhase(modPhase, instHz * 4.015)
            subPhase = advancePhase(subPhase, instHz * 0.5)
            val vane = sin(oscPhase) * 0.52 + sin(oscPhase2) * 0.36 + sin(oscPhase3) * 0.24 + sin(modPhase) * 0.14
            noiseLp += 0.07 * (white - noiseLp)
            val airWhoosh = noiseLp * (0.16 + 0.24 * spinCurve) * (0.65 + 0.35 * sin(subPhase))
            val driven = tanh((vane + airWhoosh) * (1.55 + 0.70 * spinCurve))
            return (hornBpf.processBandPass(driven) * 0.66 + hornPresenceBpf.processBandPass(driven) * 0.32 + driven * 0.42) * smoothGate(u, 0.045, 0.14) * 0.78
        }

        private fun stepFiretruckHorn(t: Double, u: Double, white: Double): Double {
            // Dry Grover 3-Chime Firetruck Air Horn: staggered PolyBLEP brass reeds + air hiss
            lfoPhase = advancePhase(lfoPhase, modRate)
            val reedVib = 1.0 + 0.008 * modDepth * sin(lfoPhase)
            val pitchSag = (1.0 - 0.032 * u + 0.018 * exp(-t / 0.038)) * reedVib
            val hz1 = baseHz * pitchSag
            val hz2 = baseHz * 1.255 * pitchSag
            val hz3 = baseHz * 1.498 * pitchSag
            oscPhase = advancePhase(oscPhase, hz1)
            oscPhase2 = advancePhase(oscPhase2, hz2)
            oscPhase3 = advancePhase(oscPhase3, hz3)
            val g1 = (t / 0.016).coerceIn(0.0, 1.0).let { it * it }
            val g2 = ((t - 0.010) / 0.016).coerceIn(0.0, 1.0).let { it * it }
            val g3 = ((t - 0.020) / 0.016).coerceIn(0.0, 1.0).let { it * it }
            val s1 = polyBlepSaw(oscPhase, hz1) * g1
            val s2 = polyBlepSaw(oscPhase2, hz2) * g2
            val s3 = polyBlepSaw(oscPhase3, hz3) * g3
            val brass = tanh((s1 * 0.56 + s2 * 0.46 + s3 * 0.42 + sin(oscPhase) * 0.38 * g1) * 2.15)
            val airBlast = white * (exp(-t / 0.045) * 0.32 + 0.03)
            return (hornBpf.processBandPass(brass) * 0.62 + hornPresenceBpf.processBandPass(brass) * 0.34 + brass * 0.46 + airBlast) * smoothGate(u, 0.012, 0.10) * 0.78
        }

        private fun stepAlarmKlaxon(t: Double, u: Double, white: Double): Double {
            // Dry Red-Alert Klaxon: "AOOOGA" pitch arc per burst, gated BEFORE horn filters for click-free decay
            val cycle = (t * modRate * 0.85) % 1.0
            val active = cycle < 0.74
            val localU = (cycle / 0.74).coerceIn(0.0, 1.0)
            val gate = if (active) smoothGate(localU, 0.05, 0.14) else 0.0
            val klaxonArc = 0.84 + (0.20 + 0.18 * modDepth) * sin(PI * localU.pow(0.75))
            val instHz = baseHz * klaxonArc
            oscPhase = advancePhase(oscPhase, instHz)
            oscPhase2 = advancePhase(oscPhase2, instHz * 0.5)
            val saw = polyBlepSaw(oscPhase, instHz)
            val sq = polyBlepPulse(oscPhase, instHz, 0.34)
            val rasp = tanh((saw * 0.70 + sq * 0.56 + sin(oscPhase2) * 0.42 + white * 0.07) * 2.25) * gate
            return (hornBpf.processBandPass(rasp) * 0.72 + hornPresenceBpf.processBandPass(rasp) * 0.36 + rasp * 0.36) * smoothGate(u, 0.01, 0.06) * 0.78
        }

        private fun stepAlarmBeep(t: Double, u: Double): Double {
            // Dry Digital Security / Piezo Alarm with PolyBLEP pulse & dual-tone beating
            val rate = if ((variantBits and 1) == 0) modRate else modRate * 1.25
            val cycle = (t * rate) % 1.0
            val duty = if ((variantBits and 2) == 0) 0.44 else 0.34
            val gate = if (cycle < duty) smoothGate(cycle / duty, 0.04, 0.08) else 0.0
            oscPhase = advancePhase(oscPhase, baseHz)
            oscPhase2 = advancePhase(oscPhase2, baseHz * (1.0 + 0.135 * (0.55 + 0.65 * modDepth)))
            oscPhase3 = advancePhase(oscPhase3, baseHz * 2.0)
            val sq = polyBlepPulse(oscPhase, baseHz, 0.5)
            val piezo = sin(oscPhase) * 0.62 + sin(oscPhase2) * 0.44 + sin(oscPhase3) * 0.14 + sq * 0.18
            return piezo * gate * smoothGate(u, 0.01, 0.05) * 0.72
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
            // "Mmmm-oooo": closed nasal "m" onset opening into deep chesty moo with organic glottal jitter
            jitterState += 0.006 * (white - jitterState)
            val pitchContour = 0.88 + 0.30 * sin(PI * u.pow(0.75)) - 0.14 * u
            lfoPhase = advancePhase(lfoPhase, modRate * (0.92 + 0.16 * jitterState))
            val vib = 1.0 + 0.022 * (0.45 + 0.75 * modDepth) * sin(lfoPhase) + 0.016 * jitterState
            val instHz = (baseHz * pitchContour * vib).coerceIn(72.0, 260.0)
            oscPhase = advancePhase(oscPhase, instHz)
            breathLp += 0.035 * (white - breathLp)
            val mouthOpen = ((u - 0.10) / 0.16).coerceIn(0.0, 1.0)
            val src = (glottalWave(oscPhase, instHz, 0.82) * (1.0 + 0.08 * jitterState) + breathLp * (0.16 + 0.08 * mouthOpen)) *
                smoothGate(u, 0.09, 0.18)
            val f1Hz = 240.0 + (290.0 * sin(PI * u.pow(0.8))) * mouthOpen
            val f2Hz = 650.0 + (410.0 * sin(PI * u.pow(0.85))) * mouthOpen
            updateAnimalFormants(tick, f1Hz, f2Hz, 2100.0)
            val vocal = runFormantBank(src, 1.15, 0.62 + 0.14 * mouthOpen, 0.22)
            return vocal * (0.86 + 0.22 * mouthOpen)
        }

        private fun stepAnimalGoat(tick: Int, t: Double, u: Double, white: Double): Double {
            // "Baaaa": organic irregular 14-18 Hz bleat vibrato + AM flutter + bright nasal formants
            jitterState += 0.010 * (white - jitterState)
            val pitchContour = 1.06 + 0.12 * sin(PI * u) - 0.20 * u
            lfoPhase = advancePhase(lfoPhase, modRate * (0.88 + 0.28 * abs(jitterState)))
            val bleatSin = sin(lfoPhase)
            val instHz = (baseHz * pitchContour * (1.0 + 0.068 * modDepth * bleatSin + 0.018 * jitterState)).coerceIn(130.0, 520.0)
            oscPhase = advancePhase(oscPhase, instHz)
            val bleatAmp = (0.60 + 0.40 * (0.5 + 0.5 * bleatSin)) * (1.0 + 0.10 * jitterState)
            breathLp += 0.09 * (white - breathLp)
            val src = (glottalWave(oscPhase, instHz, 0.34) + breathLp * 0.16) * bleatAmp * smoothGate(u, 0.035, 0.14)
            val f1Hz = 620.0 + 150.0 * sin(PI * u)
            val f2Hz = 1480.0 + 240.0 * (1.0 - u)
            updateAnimalFormants(tick, f1Hz, f2Hz, 2680.0)
            return runFormantBank(src, 1.04, 0.98, 0.50)
        }

        private fun stepAnimalWolf(tick: Int, t: Double, u: Double, white: Double): Double {
            // "Awooooo": breathy onset rising to haunting sustained peak with organic jitter & vibrato
            jitterState += 0.005 * (white - jitterState)
            val contour = when {
                u < 0.28 -> 0.72 + 0.72 * sin(PI * 0.5 * (u / 0.28))
                u < 0.72 -> 1.44 + 0.06 * sin(PI * ((u - 0.28) / 0.44))
                else -> 1.44 - 0.44 * ((u - 0.72) / 0.28).pow(1.2)
            }
            lfoPhase = advancePhase(lfoPhase, modRate * (0.94 + 0.12 * jitterState))
            val vib = 1.0 + 0.028 * (0.45 + 0.65 * modDepth) * sin(lfoPhase) * u.coerceIn(0.0, 1.0) + 0.012 * jitterState
            val instHz = (baseHz * contour * vib).coerceIn(160.0, 920.0)
            oscPhase = advancePhase(oscPhase, instHz)
            breathLp += 0.055 * (white - breathLp)
            val breathAmt = 0.22 + 0.14 * exp(-u * 5.0)
            val src = (sin(oscPhase) * 0.52 + glottalWave(oscPhase, instHz, 0.68) * 0.52 + breathLp * breathAmt) *
                smoothGate(u, 0.11, 0.22) * (1.0 + 0.06 * jitterState)
            val f1Hz = 350.0 + 350.0 * (contour - 0.72).coerceIn(0.0, 0.9)
            val f2Hz = 800.0 + 440.0 * (contour - 0.72).coerceIn(0.0, 0.9)
            updateAnimalFormants(tick, f1Hz, f2Hz, 2350.0)
            return runFormantBank(src, 1.18, 0.80, 0.30)
        }

        private fun stepAnimalDog(tick: Int, t: Double, u: Double, white: Double): Double {
            // Click-free double bark "WOUF! WOUF!": formant bank runs continuously so silence decays naturally
            jitterState += 0.022 * (white - jitterState)
            val isSecond = u >= 0.48
            val barkWindow = when {
                u < 0.40 -> u / 0.40
                u in 0.48..0.95 -> (u - 0.48) / 0.47
                else -> -1.0
            }
            val src: Double
            val chest: Double
            if (barkWindow >= 0.0) {
                val atkEnv = 0.5 * (1.0 - cos(PI * (barkWindow / 0.09).coerceIn(0.0, 1.0)))
                val decEnv = exp(-maxOf(0.0, barkWindow - 0.09) * 3.2) *
                    (0.5 * (1.0 + cos(PI * ((barkWindow - 0.78) / 0.22).coerceIn(0.0, 1.0))))
                val bEnv = atkEnv * decEnv
                val pitchBoost = if (isSecond) 1.09 else 1.0
                val pitchArc = (0.76 + (0.60 + 0.30 * modDepth) * exp(-barkWindow * 3.8) - 0.26 * barkWindow) * (1.0 + 0.045 * jitterState)
                val instHz = (baseHz * pitchBoost * pitchArc).coerceIn(85.0, 440.0)
                oscPhase = advancePhase(oscPhase, instHz)
                oscPhase2 = advancePhase(oscPhase2, instHz * 0.5)
                breathLp += 0.18 * (white - breathLp)
                val plosiveHuff = white * exp(-barkWindow * 14.0) * 0.65
                val tailBreath = breathLp * (0.48 + 0.38 * barkWindow)
                chest = sin(oscPhase2) * exp(-barkWindow * 7.5) * 0.32 * bEnv
                src = tanh((glottalWave(oscPhase, instHz, 0.35) * 1.12 + tailBreath + plosiveHuff) * 1.95) * bEnv
                val f1Hz = 500.0 + 260.0 * exp(-barkWindow * 4.0) - 140.0 * barkWindow
                val f2Hz = 1280.0 - 440.0 * barkWindow
                updateAnimalFormants(tick, f1Hz, f2Hz, 2350.0)
            } else {
                src = 0.0
                chest = 0.0
            }
            return runFormantBank(src, 1.16, 0.80, 0.38) + chest
        }

        private fun stepAnimalCat(tick: Int, t: Double, u: Double, white: Double): Double {
            // "Mmmm-ee-aa-ow": nasal consonant onset + expressive feline vowel glide + organic jitter
            jitterState += 0.008 * (white - jitterState)
            val pitchArc = 0.84 + 0.60 * sin(PI * u.pow(0.76)) - 0.20 * u
            lfoPhase = advancePhase(lfoPhase, modRate * (0.94 + 0.14 * jitterState))
            val vib = 1.0 + 0.020 * (0.45 + 0.70 * modDepth) * sin(lfoPhase) + 0.014 * jitterState
            val instHz = (baseHz * pitchArc * vib).coerceIn(250.0, 1250.0)
            oscPhase = advancePhase(oscPhase, instHz)
            breathLp += 0.09 * (white - breathLp)
            val openMouth = ((u - 0.10) / 0.12).coerceIn(0.0, 1.0)
            val src = (glottalWave(oscPhase, instHz, 0.55) * 0.78 + sin(oscPhase) * 0.24 + breathLp * (0.12 + 0.08 * exp(-u * 6.0))) *
                smoothGate(u, 0.06, 0.16) * (0.76 + 0.24 * openMouth)
            val f1Hz = when {
                u < 0.14 -> 260.0 + 80.0 * (u / 0.14)
                u < 0.52 -> 340.0 + 490.0 * ((u - 0.14) / 0.38)
                else -> 830.0 - 430.0 * ((u - 0.52) / 0.48)
            }
            val f2Hz = when {
                u < 0.14 -> 1150.0 + 1150.0 * (u / 0.14)
                else -> 2300.0 - 1420.0 * ((u - 0.14) / 0.86).pow(0.85)
            }
            updateAnimalFormants(tick, f1Hz, f2Hz, 3050.0)
            return runFormantBank(src, 1.04, 0.74 + 0.36 * openMouth, 0.40 * openMouth)
        }

        private fun stepAnimalElephant(tick: Int, t: Double, u: Double, white: Double): Double {
            // Powerful dry brassy elephant trumpet: upward blast + organic irregular flutter + trunk air roar
            jitterState += 0.018 * (white - jitterState)
            flutterState += 0.045 * (white - flutterState)
            val contour = when {
                u < 0.24 -> 0.72 + 1.22 * (u / 0.24).pow(0.72)
                u < 0.64 -> 1.94 - 0.16 * ((u - 0.24) / 0.40)
                else -> 1.78 - 0.82 * ((u - 0.64) / 0.36).pow(1.25)
            }
            val flutterEnv = sin(PI * u.coerceIn(0.0, 1.0)).pow(0.7)
            val flutterRate = (modRate * 0.65) * (0.72 + 0.58 * abs(jitterState))
            lfoPhase = advancePhase(lfoPhase, flutterRate)
            val organicFlutter = (sin(lfoPhase) * 0.55 + flutterState * 1.45).coerceIn(-1.0, 1.0) * flutterEnv
            val instHz = (baseHz * contour * (1.0 + 0.038 * modDepth * organicFlutter + 0.018 * jitterState)).coerceIn(170.0, 1380.0)
            oscPhase = advancePhase(oscPhase, instHz)
            oscPhase2 = advancePhase(oscPhase2, instHz * 2.005)
            oscPhase3 = advancePhase(oscPhase3, instHz * 3.012)
            breathLp += 0.16 * (white - breathLp)
            val airRoar = (breathLp * 0.42 + white * 0.18 * exp(-t / 0.08)) * (0.65 + 0.45 * (1.0 - u))
            val brassWave = glottalWave(oscPhase, instHz, 0.18) * 1.25 + sin(oscPhase2) * 0.60 + sin(oscPhase3) * 0.34
            val flutterAmp = 0.82 + 0.18 * organicFlutter
            val reed = tanh((brassWave + airRoar) * (2.25 + 0.45 * flutterEnv)) * flutterAmp * smoothGate(u, 0.025, 0.16)
            val f1Hz = 620.0 + 260.0 * (contour - 0.72).coerceIn(0.0, 1.2)
            val f2Hz = 1320.0 + 480.0 * (contour - 0.72).coerceIn(0.0, 1.2)
            updateAnimalFormants(tick, f1Hz, f2Hz, 2600.0)
            val horn = runFormantBank(reed, 0.98, 0.92, 0.54)
            val directBrass = hornBpf.processBandPass(reed) * 0.30
            return (horn + directBrass) * 0.88
        }
    }
}
