package com.dedanche.sp404companion.core.audio

import com.dedanche.sp404companion.core.audio.DrumVoice.*
import kotlin.random.Random

enum class VaRhythmModel(val label: String) {
    VA("VA"), TR808("8X8"), TR909("9X9"), SDSV("SDS"), TR606("6X6")
}

/**
 * Center settings for the modeled machines. Decays are envelope time constants,
 * not full hit lengths. Genre voicings move the controls around those settings.
 * The 808 centers follow Michael Fischer's 1994 recordings and the 909 centers
 * follow Jason Baker's 1995 dry recordings. Only derived parameters are stored.
 */
object VaRhythmKits {
    private data class Pad(val name: String, val patch: DrumPatch, val choke: Int = 0)

    private fun pad(
        name: String, voice: DrumVoice, pitch: Float, decay: Float, tone: Float,
        sweep: Float = 0f, noise: Float = 0f, bridge: Float = 0f, choke: Int = 0
    ): Pad = Pad(name, DrumPatch(
        voice, pitch, decay, sweep, noise, tone,
        attackMs = 0.25f, level = 0.84f,
        velocityTone = 0.35f, velocityAttack = 0.25f,
        resonance = 0.71f, bridgeMix = bridge,
        driveCharacter = DriveCharacter.CLEAN
    ), choke)

    private fun conga(name: String, pitch: Float, decay: Float): Pad =
        pad(name, DrumVoice.PERC, pitch, decay, 2400f, sweep = .08f, bridge = 0.94f).let {
            it.copy(patch = it.patch.copy(percMode = PercMode.CONGA))
        }

    // Calibrated to real TR-808 hardware measurements (pure scalar circuit/envelope parameters, 0 samples)
    private val tr808 = listOf(
        conga("Low Conga", 188f, 95f),
        conga("Mid Conga", 272f, 68f),
        pad("Bass Drum", KICK, 52f, 260f, 950f, .24f, bridge = .94f).let {
            it.copy(patch = it.patch.copy(pitchDecayMs = 18f))
        },
        pad("Snare Drum", SNARE, 180f, 48f, 8800f, 0f, .86f, .92f).let {
            it.copy(patch = it.patch.copy(noiseDecayMs = 72f, snareSnappy = .68f))
        },
        pad("Closed Hat", CLOSED_HAT, 360f, 26f, 16600f, choke = ChokeGroups.HATS),
        pad("Maracas", SHAKER, 5500f, 26f, 16800f, noise = .96f).let {
            it.copy(patch = it.patch.copy(noiseDecayMs = 28f))
        },
        pad("Open Hat", OPEN_HAT, 360f, 240f, 15600f, choke = ChokeGroups.HATS),
        pad("Rim Shot", RIMSHOT, 460f, 20f, 9000f, noise = .02f, bridge = .94f),
        pad("Hand Clap", CLAP, 350f, 105f, 7200f, noise = .96f).let {
            it.copy(patch = it.patch.copy(clapSpreadMs = 12.6f, noiseDecayMs = 105f))
        },
        tom808("Low Tom", 82f, 125f, 1400f),
        tom808("High Tom", 166f, 68f, 2300f),
        pad("Cowbell", COWBELL, 540f, 260f, 9000f).let {
            it.copy(patch = it.patch.copy(bellRatio = 800f / 540f, bellDamping = .28f))
        },
        conga("High Conga", 372f, 52f),
        pad("Clave", PERC, 820f, 24f, 7600f, bridge = .92f),
        tom808("Mid Tom", 118f, 92f, 1800f),
        pad("Cymbal", CYMBAL, 4200f, 480f, 12400f)
    )

    private fun tom808(name: String, pitch: Float, decay: Float, tone: Float): Pad =
        pad(name, TOM, pitch, decay, tone, sweep = .12f, noise = .016f, bridge = .94f).let {
            it.copy(patch = it.patch.copy(pitchDecayMs = 16f, noiseDecayMs = decay * 0.55f))
        }

    // Keep service-chart tuning. LC50/MC50/HC50 reach 90% energy at 89/45/40 ms.
    // The conga resonator uses 1.15 times the patch decay before diode damping.
    private val tr808Factory = listOf(
        conga("Low Conga", 185f, 63f),
        conga("Mid Conga", 280f, 33f),
        pad("Bass Drum", KICK, 51.2f, 264f, 950f, .24f, bridge = .94f).let {
            it.copy(patch = it.patch.copy(pitchDecayMs = 18f))
        },
        pad("Snare Drum", SNARE, 172.5f, 25f, 8800f, noise = .86f, bridge = .92f).let {
            it.copy(patch = it.patch.copy(noiseDecayMs = 30f, snareSnappy = .66f))
        },
        pad("Closed Hat", CLOSED_HAT, 340f, 21f, 17400f, choke = ChokeGroups.HATS),
        pad("Maracas", SHAKER, 5500f, 17f, 16800f, noise = .96f),
        pad("Open Hat", OPEN_HAT, 340f, 115f, 15600f, choke = ChokeGroups.HATS),
        pad("Rim Shot", RIMSHOT, 473f, 9f, 9000f, noise = .02f, bridge = .94f),
        pad("Hand Clap", CLAP, 350f, 30f, 8600f, noise = .96f).let {
            it.copy(patch = it.patch.copy(clapSpreadMs = 12.6f))
        },
        tom808("Low Tom", 90f, 89f, 1400f),
        tom808("High Tom", 185f, 41f, 2300f),
        pad("Cowbell", COWBELL, 540f, 87f, 6800f).let {
            it.copy(patch = it.patch.copy(bellRatio = 800f / 540f, bellDamping = .28f))
        },
        conga("High Conga", 400f, 29f),
        // The clave's sounding mode is 3.06 times its control frequency.
        pad("Clave", PERC, 792f, 10f, 7600f, bridge = .92f),
        tom808("Mid Tom", 135f, 58f, 1800f),
        pad("Cymbal", CYMBAL, 4000f, 590f, 15800f)
    ).mapIndexed { index, pad ->
        pad.copy(patch = pad.patch.copy(
            rhythmModel = VaRhythmModel.TR808, calibratedTr808 = true, refinedTr808Transients = true,
            seed = 80800 + index
        ).validated())
    }

    private val tr808Short = tr808Factory.mapIndexed { index, pad ->
        val patch = when (index) {
            2 -> pad.patch.copy(pitchHz = 59f, decayMs = 20f)
            7 -> pad.patch.copy(pitchHz = 481f, decayMs = 16f)
            11 -> pad.patch.copy(pitchHz = 578f, decayMs = 74f)
            13 -> pad.patch.copy(pitchHz = 870f, decayMs = 8f)
            else -> return@mapIndexed pad
        }
        pad.copy(patch = patch.validated())
    }

    private fun kick909(name: String, pitch: Float, decay: Float, click: Float): Pad =
        pad(name, KICK, pitch, decay, 3800f, .72f, .10f, choke = ChokeGroups.BASS).let {
            it.copy(patch = it.patch.copy(
                pitchDecayMs = 17f, clickType = Sub808Click.ANALOG_TICK, clickLevel = click,
                drive = 0.16f, transientPunch = .20f
            ))
        }

    // Calibrated to real TR-909 hardware measurements (pure scalar circuit/envelope parameters, 0 samples)
    private val tr909 = listOf(
        kick909("Long Bass Drum", 52f, 102f, .32f),
        kick909("Short Bass Drum", 56f, 38f, .48f),
        kick909("Bass Drum", 53f, 64f, .42f),
        pad("Snare Drum", SNARE, 182f, 46f, 12400f, .46f, .92f).let {
            it.copy(patch = it.patch.copy(pitchDecayMs = 7f, noiseDecayMs = 64f, snareSnappy = .74f))
        },
        pad("Closed Hat", CLOSED_HAT, 360f, 34f, 16800f, choke = ChokeGroups.HATS),
        pad("Tight Closed Hat", CLOSED_HAT, 360f, 20f, 16400f, choke = ChokeGroups.HATS),
        pad("Open Hat", OPEN_HAT, 360f, 165f, 16800f, choke = ChokeGroups.HATS),
        pad("Rim Shot", RIMSHOT, 220f, 22f, 9600f, noise = .02f),
        pad("Hand Clap", CLAP, 315f, 95f, 9400f, noise = .96f).let {
            it.copy(patch = it.patch.copy(clapSpreadMs = 10.8f, noiseDecayMs = 95f))
        },
        pad("Low Tom", TOM, 86f, 125f, 2400f, .46f, .16f),
        pad("High Tom", TOM, 174f, 84f, 3200f, .50f, .16f),
        pad("Ride", CYMBAL, 4200f, 680f, 15800f).let {
            it.copy(patch = it.patch.copy(articulation = VoiceArticulation.RIDE))
        },
        pad("Soft Snare", SNARE, 180f, 34f, 9600f, .38f, .80f).let {
            it.copy(patch = it.patch.copy(pitchDecayMs = 7f, noiseDecayMs = 44f, snareSnappy = .50f, level = .60f))
        },
        pad("Mid Tom", TOM, 124f, 102f, 2800f, .48f, .16f),
        pad("Soft Rim Shot", RIMSHOT, 220f, 20f, 8200f, noise = .015f).let {
            it.copy(patch = it.patch.copy(level = .60f))
        },
        pad("Crash", CYMBAL, 4400f, 820f, 15200f)
    )

    private fun snare909(name: String, decay: Float, noiseDecay: Float, snappy: Float, level: Float): Pad =
        pad(name, SNARE, 149.5f, decay, 11500f, .05f, .92f).let {
            it.copy(patch = it.patch.copy(
                attackMs = 4f, pitchDecayMs = 7f, noiseDecayMs = noiseDecay, snareSnappy = snappy, level = level
            ))
        }

    // Jason Baker's dry takes near the center controls, plus short/long and soft variations.
    private val tr909Factory = listOf(
        kick909("Long Bass Drum", 49f, 119f, .32f),
        kick909("Short Bass Drum", 55f, 48f, .48f).let {
            it.copy(patch = it.patch.copy(attackMs = 4f))
        },
        kick909("Bass Drum", 49f, 89f, .42f),
        snare909("Snare Drum", 35f, 50f, .67f, .84f),
        pad("Closed Hat", CLOSED_HAT, 360f, 38f, 16200f, choke = ChokeGroups.HATS),
        pad("Tight Closed Hat", CLOSED_HAT, 360f, 11f, 15200f, choke = ChokeGroups.HATS).let {
            it.copy(patch = it.patch.copy(articulation = VoiceArticulation.PEDAL))
        },
        pad("Open Hat", OPEN_HAT, 360f, 123f, 16800f, choke = ChokeGroups.HATS).let {
            it.copy(patch = it.patch.copy(attackMs = 7f))
        },
        pad("Rim Shot", RIMSHOT, 222f, 27f, 9000f, noise = .02f),
        pad("Hand Clap", CLAP, 315f, 39f, 9400f, noise = .96f).let {
            it.copy(patch = it.patch.copy(clapSpreadMs = 10.8f))
        },
        // Baker LT3D7, MT3D7 and HT3D7. Leave room for the pitch sweep above the tuning.
        pad("Low Tom", TOM, 80f, 65f, 2750f, .44f, .27f),
        pad("High Tom", TOM, 126f, 42f, 3350f, .40f, .25f),
        pad("Ride", CYMBAL, 4320f, 394f, 17400f).let {
            it.copy(patch = it.patch.copy(attackMs = 3f, articulation = VoiceArticulation.RIDE, level = .56f))
        },
        snare909("Soft Snare", 31f, 29f, .27f, .60f),
        pad("Mid Tom", TOM, 106f, 45f, 3100f, .46f, .28f),
        pad("Soft Rim Shot", RIMSHOT, 222f, 27f, 9000f, noise = .015f).let {
            it.copy(patch = it.patch.copy(level = .60f))
        },
        pad("Crash", CYMBAL, 4400f, 250f, 15200f)
    ).mapIndexed { index, pad ->
        pad.copy(patch = pad.patch.copy(
            rhythmModel = VaRhythmModel.TR909, calibratedTr909 = true, seed = 90900 + index
        ).validated())
    }

    private fun sdsPad(
        name: String, voice: DrumVoice, pitch: Float, decay: Float, tone: Float,
        sweep: Float = 0.78f, noise: Float = 0.14f, noiseDecayMs: Float = 0f,
        res: Float = 2.2f, fEnv: Float = 24f, filterDecayMs: Float = 42f,
        pitchDecayMs: Float = 26f, click: Float = 0.55f, snappy: Float = 0.72f,
        percMode: PercMode = PercMode.WOODBLOCK, level: Float = 0.85f, choke: Int = 0
    ): Pad = Pad(name, DrumPatch(
        voice = voice, pitchHz = pitch, decayMs = decay, sweep = sweep, noise = noise,
        toneHz = tone, drive = 0.18f, attackMs = 0.25f, level = level,
        pitchDecayMs = pitchDecayMs, noiseDecayMs = noiseDecayMs,
        velocityTone = 0.45f, velocityAttack = 0.20f,
        resonance = res, filterEnvSemi = fEnv, filterDecayMs = filterDecayMs,
        snareSnappy = snappy, percMode = percMode, bridgeMix = 0f,
        clickType = Sub808Click.ANALOG_TICK, clickLevel = click,
        driveCharacter = DriveCharacter.TAPE_WARMTH, rhythmModel = VaRhythmModel.SDSV
    ), choke)

    // Iconic Simmons SDS-V hexagonal analog drum synth kit in canonical [VA] slot layout.
    // SDS5 reference measurements and render targets: docs/sdsv-calibration.md.
    // Shared tuning preserves the four tom intervals.
    private val sdsv = listOf(
        sdsPad("Hex Sub Kick", KICK, 65f, 95f, 2050f, sweep = 0.64f, noise = 0.32f, noiseDecayMs = 24f, res = 2.2f, fEnv = 28f, filterDecayMs = 36f, pitchDecayMs = 29f, click = 0.75f, choke = ChokeGroups.BASS),
        sdsPad("Hex Laser Zap", PERC, 290f, 165f, 3800f, sweep = 0.98f, noise = 0.16f, noiseDecayMs = 45f, res = 3.8f, fEnv = 40f, filterDecayMs = 68f, pitchDecayMs = 48f, click = 0.68f, percMode = PercMode.AGOGO),
        sdsPad("Hex Bass Drum", KICK, 93f, 62f, 2750f, sweep = 0.47f, noise = 0.35f, noiseDecayMs = 18f, res = 2.6f, fEnv = 32f, filterDecayMs = 28f, pitchDecayMs = 19f, click = 0.84f, choke = ChokeGroups.BASS),
        sdsPad("Hex Snare", SNARE, 184f, 80f, 3390f, sweep = 0.72f, noise = 0.66f, noiseDecayMs = 85f, res = 1.55f, fEnv = 15f, filterDecayMs = 32f, pitchDecayMs = 27f, click = 0.66f, snappy = 0.76f),
        sdsPad("Hex Closed Hat", CLOSED_HAT, 390f, 20f, 10700f, sweep = 0.06f, noise = 0.66f, noiseDecayMs = 22f, res = 1.9f, fEnv = 14f, filterDecayMs = 26f, click = 0.18f, choke = ChokeGroups.HATS),
        sdsPad("Hex Tight Hat", CLOSED_HAT, 430f, 8f, 11000f, sweep = 0.04f, noise = 0.60f, noiseDecayMs = 8f, res = 2.1f, fEnv = 16f, filterDecayMs = 18f, click = 0.22f, choke = ChokeGroups.HATS).let {
            it.copy(patch = it.patch.copy(articulation = VoiceArticulation.PEDAL))
        },
        sdsPad("Hex Open Hat", OPEN_HAT, 580f, 332f, 11500f, sweep = 0.06f, noise = 0.72f, noiseDecayMs = 350f, res = 1.7f, fEnv = 12f, filterDecayMs = 65f, click = 0.16f, choke = ChokeGroups.HATS),
        sdsPad("Hex Rim Clack", RIMSHOT, 2480f, 9f, 4700f, sweep = 0.14f, noise = 0.18f, noiseDecayMs = 9f, res = 1.6f, fEnv = 8f, filterDecayMs = 24f, pitchDecayMs = 14f, click = 0.78f),
        sdsPad("Hex Clap", CLAP, 340f, 96f, 6800f, sweep = 0.08f, noise = 0.94f, noiseDecayMs = 112f, res = 2.3f, fEnv = 18f, filterDecayMs = 52f, click = 0.32f),
        sdsPad("Hex Low Tom", TOM, 116f, 171f, 2820f, sweep = 0.62f, noise = 0.42f, noiseDecayMs = 67f, res = 2.7f, fEnv = 32f, filterDecayMs = 56f, pitchDecayMs = 30f, click = 0.68f),
        sdsPad("Hex High Tom", TOM, 232f, 138f, 3700f, sweep = 0.56f, noise = 0.43f, noiseDecayMs = 47f, res = 3.0f, fEnv = 34f, filterDecayMs = 44f, pitchDecayMs = 24f, click = 0.72f),
        sdsPad("Hex Cowbell", COWBELL, 560f, 135f, 7600f, sweep = 0.18f, noise = 0.08f, noiseDecayMs = 22f, res = 2.2f, fEnv = 16f, filterDecayMs = 35f, click = 0.42f),
        sdsPad("Hex Tight Snare", SNARE, 220f, 71f, 3860f, sweep = 0.69f, noise = 0.61f, noiseDecayMs = 68f, res = 1.6f, fEnv = 16f, filterDecayMs = 23f, pitchDecayMs = 23f, click = 0.72f, snappy = 0.68f, level = 0.76f),
        sdsPad("Hex Mid Tom", TOM, 174f, 152f, 3260f, sweep = 0.6f, noise = 0.43f, noiseDecayMs = 56f, res = 2.8f, fEnv = 33f, filterDecayMs = 50f, pitchDecayMs = 27f, click = 0.70f),
        sdsPad("Hex Floor Tom", TOM, 77.4f, 207f, 2450f, sweep = 0.64f, noise = 0.41f, noiseDecayMs = 77f, res = 2.5f, fEnv = 30f, filterDecayMs = 64f, pitchDecayMs = 34f, click = 0.64f),
        sdsPad("Hex Crash", CYMBAL, 4300f, 460f, 13200f, sweep = 0.04f, noise = 0.74f, noiseDecayMs = 480f, res = 1.6f, fEnv = 12f, filterDecayMs = 95f, click = 0.20f)
    ).mapIndexed { index, pad -> pad.copy(patch = pad.patch.copy(seed = 50500 + index).validated()) }

    private fun voiceSdsV(
        center: DrumPatch,
        flavor: KitFlavor,
        random: Random,
        sharedTomPitchScale: Float = 1f
    ): DrumPatch {
        val decayScale: Float
        val noiseDecayScale: Float
        val pitchScale: Float
        val driveBoost: Float
        val resBoost: Float
        val toneScale: Float
        val clickBoost: Float
        val fEnvBoost: Float
        val driveChar: DriveCharacter
        val pitchDecayScale: Float
        val filterDecayScale: Float
        val sweepBoost: Float
        val noiseBoost: Float
        val snappyBoost: Float
        val attackOverride: Float
        when (flavor) {
            KitFlavor.SDSV_ELECTRO -> {
                decayScale = 0.78f
                noiseDecayScale = 0.80f
                pitchScale = if (center.voice in setOf(TOM, SNARE, PERC)) 1.07f else 1.02f
                driveBoost = 0.14f
                resBoost = 0.6f
                toneScale = 1.18f
                clickBoost = 0.14f
                fEnvBoost = 6f
                pitchDecayScale = 0.82f
                filterDecayScale = 0.80f
                sweepBoost = 0.04f
                noiseBoost = 0f
                snappyBoost = 0f
                attackOverride = center.attackMs
                driveChar = if (center.voice in setOf(KICK, SNARE, TOM)) DriveCharacter.TUBE_ASYMMETRIC else DriveCharacter.TAPE_WARMTH
            }
            KitFlavor.SDSV_SYNTHWAVE -> {
                decayScale = if (center.voice == TOM) 1.28f else if (center.voice == KICK) 1.16f else 1.12f
                noiseDecayScale = if (center.voice == SNARE) 1.42f else 1.22f
                pitchScale = if (center.voice == KICK) 0.94f else 0.97f
                driveBoost = 0.10f
                resBoost = 0.3f
                toneScale = 0.90f
                clickBoost = 0.04f
                fEnvBoost = 2f
                pitchDecayScale = 1.12f
                filterDecayScale = 1.25f
                sweepBoost = 0f
                noiseBoost = 0f
                snappyBoost = if (center.voice == SNARE) 0.08f else 0f
                attackOverride = center.attackMs
                driveChar = DriveCharacter.TAPE_WARMTH
            }
            KitFlavor.SDSV_INDUSTRIAL -> {
                // Compensate for wavefold gain on quiet tails without flattening the attack.
                decayScale = if (center.voice == KICK) .82f else .78f
                noiseDecayScale = 1.08f
                pitchScale = if (center.voice == TOM) 0.92f else 1.0f
                driveBoost = if (center.voice == TOM || center.voice == SNARE) .26f else .33f
                resBoost = 1.3f
                toneScale = if (center.voice == SNARE) 1.05f else 1.30f
                clickBoost = 0.18f
                fEnvBoost = 8f
                pitchDecayScale = 0.90f
                filterDecayScale = 0.92f
                sweepBoost = 0.08f
                noiseBoost = if (center.voice in setOf(TOM, SNARE, PERC)) 0.10f else 0f
                snappyBoost = 0f
                attackOverride = 0.15f
                driveChar = DriveCharacter.WAVEFOLD
            }
            else -> {
                decayScale = 1.0f
                noiseDecayScale = 1.0f
                pitchScale = 1.0f
                driveBoost = 0.0f
                resBoost = 0.0f
                toneScale = 1.0f
                clickBoost = 0.0f
                fEnvBoost = 0f
                pitchDecayScale = 1.0f
                filterDecayScale = 1.0f
                sweepBoost = 0f
                noiseBoost = 0f
                snappyBoost = 0f
                attackOverride = center.attackMs
                driveChar = DriveCharacter.TAPE_WARMTH
            }
        }
        val isMetal = center.voice == CLOSED_HAT || center.voice == OPEN_HAT || center.voice == CYMBAL
        val pJitter = if (center.voice == TOM) sharedTomPitchScale else random.nextDouble(0.985, 1.015).toFloat()
        val nextPitch = if (isMetal) center.pitchHz else (center.pitchHz * pitchScale * pJitter).coerceIn(30f, 16000f)
        val decayJitter = random.nextDouble(0.93, 1.07).toFloat()
        val nextNoiseDecay = if (center.noiseDecayMs > 0f) {
            (center.noiseDecayMs * noiseDecayScale * decayJitter).coerceIn(5f, 2200f)
        } else 0f
        return center.copy(
            pitchHz = nextPitch,
            decayMs = center.decayMs * decayScale * decayJitter,
            noiseDecayMs = nextNoiseDecay,
            pitchDecayMs = (center.pitchDecayMs * pitchDecayScale).coerceIn(4f, 300f),
            filterDecayMs = (center.filterDecayMs * filterDecayScale).coerceIn(8f, 600f),
            sweep = (center.sweep + sweepBoost).coerceIn(0f, 1f),
            noise = (center.noise + noiseBoost).coerceIn(0f, 1f),
            snareSnappy = (center.snareSnappy + snappyBoost).coerceIn(0f, 1f),
            attackMs = attackOverride.coerceIn(0.1f, 30f),
            transientPunch = when {
                flavor == KitFlavor.SDSV_INDUSTRIAL && center.voice in setOf(TOM, KICK, SNARE, PERC, CLAP) -> .58f
                center.voice == KICK -> .26f
                else -> center.transientPunch
            },
            drive = (center.drive + driveBoost).coerceIn(0f, 1f),
            resonance = (center.resonance + resBoost).coerceIn(0.5f, 8f),
            toneHz = (center.toneHz * toneScale).coerceIn(400f, 18000f),
            clickLevel = (center.clickLevel + clickBoost).coerceIn(0f, 1f),
            filterEnvSemi = (center.filterEnvSemi + fEnvBoost).coerceIn(-36f, 48f),
            bridgeMix = 0f,
            driveCharacter = driveChar,
            seed = random.nextInt(1, Int.MAX_VALUE)
        ).validated()
    }

    private fun pads(flavor: KitFlavor): List<Pad> = when {
        flavor == KitFlavor.TR808_CLASSIC -> tr808
        flavor == KitFlavor.TR808_SHORT -> tr808Short
        flavor.rhythmModel == VaRhythmModel.TR808 -> tr808Factory
        flavor == KitFlavor.TR909_CLASSIC -> tr909
        flavor.rhythmModel == VaRhythmModel.TR909 -> tr909Factory
        flavor.rhythmModel == VaRhythmModel.SDSV -> sdsv
        flavor.rhythmModel == VaRhythmModel.TR606 -> tr606
        else -> error("No dedicated voice layout for VA")
    }

    private val tr606: List<Pad> by lazy {
        List(Tr606Hardware.VOICE_COUNT) { index ->
            val info = requireNotNull(Tr606Hardware.info(Tr606Hardware.FIRST_ID + index))
            val voice = requireNotNull(Tr606Hardware.drumVoice(Tr606Hardware.FIRST_ID + index))
            val patch = DrumPatch(
                voice = voice,
                pitchHz = info.nominalHz.coerceIn(30f, 16000f),
                decayMs = info.nominalDecayMs.coerceIn(15f, 2200f),
                sweep = 0f,
                noise = 0.25f,
                toneHz = 9500f,
                attackMs = 0.25f,
                drive = 0.20f,
                level = 0.88f,
                resonance = 0.71f,
                bridgeMix = 0f,
                driveCharacter = DriveCharacter.CLEAN,
                rhythmModel = VaRhythmModel.TR606,
                seed = Tr606Hardware.SEED_BASE + index
            )
            Pad(info.padLabel, patch, info.muteGroup)
        }
    }

    private fun voiceTr606(base: DrumPatch, flavor: KitFlavor, random: Random): DrumPatch {
        // Keep the factory circuit stable. The other banks vary noise without changing circuit ID.
        if (flavor == KitFlavor.TR606_CLASSIC) return base.copy(toneHz = 18000f).validated()
        val pitchJitter = 1f + (random.nextFloat() * 2f - 1f) * 0.025f
        val decayJitter = 1f + (random.nextFloat() * 2f - 1f) * 0.02f
        val snappyJitter = (random.nextFloat() * 2f - 1f) * 0.02f
        val isLow = base.voice == KICK || base.voice == TOM
        val accent: Float
        val snappy: Float
        val decayScale: Float
        val toneHz: Float
        val pitchScale: Float
        when (flavor) {
            KitFlavor.TR606_ACID -> { accent = 0.58f; snappy = 0.44f; decayScale = if (isLow) 1.28f else 1.04f; toneHz = 11500f; pitchScale = 1.0f }
            KitFlavor.TR606_ELECTRO -> { accent = 0.38f; snappy = 0.68f; decayScale = 0.82f; toneHz = 15500f; pitchScale = 1.02f }
            KitFlavor.TR606_INDUSTRIAL -> { accent = 0.88f; snappy = 0.78f; decayScale = 1.08f; toneHz = 9800f; pitchScale = 0.97f }
            else -> { accent = 0.20f; snappy = 0.25f; decayScale = 1.0f; toneHz = 14500f; pitchScale = 1.0f }
        }
        return base.copy(
            pitchHz = (base.pitchHz * pitchJitter * pitchScale).coerceIn(30f, 16000f),
            decayMs = (base.decayMs * decayScale * decayJitter).coerceIn(15f, 2200f),
            toneHz = toneHz,
            drive = (accent * 0.85f).coerceIn(0f, 1f),
            noise = (snappy + snappyJitter).coerceIn(0f, 1f),
            seed = base.seed xor (random.nextInt() and 0x7ffffff0)
        ).validated()
    }

    fun generate(
        flavor: KitFlavor,
        random: Random,
        activePadIndices: Set<Int>,
        checkCancelled: () -> Unit
    ): List<KitPad> {
        val sharedTomScale = sharedPitchScale(DrumVoice.TOM, flavor, random)
        val sharedCongaScale = if (flavor.rhythmModel == VaRhythmModel.TR808) {
            sharedPitchScale(DrumVoice.PERC, flavor, random)
        } else 1f
        val sdsTomScale = if (flavor.rhythmModel == VaRhythmModel.SDSV) random.nextDouble(0.96, 1.04).toFloat() else 1f
        val prepared = ArrayList<KitPad>(16)
        pads(flavor).forEachIndexed { index, pad ->
            checkCancelled()
            val patch = when {
                flavor.rhythmModel == VaRhythmModel.SDSV -> voiceSdsV(pad.patch, flavor, random, sdsTomScale)
                flavor.rhythmModel == VaRhythmModel.TR606 -> voiceTr606(pad.patch, flavor, random)
                flavor.isFixedPreset -> pad.patch
                else -> {
                    val fixedScale = when {
                        pad.patch.voice == DrumVoice.TOM -> sharedTomScale
                        pad.patch.percMode == PercMode.CONGA -> sharedCongaScale
                        else -> null
                    }
                    voicePatch(pad.patch, flavor, random, fixedScale, index)
                }
            }
            val candidate = KitPad(index, pad.name, ShortArray(0), pad.choke, drumPatch = patch)
            prepared += if (!flavor.isFixedPreset && SynthesisRenderProfile.current.expressive)
                candidate.separateStrike(prepared) else candidate
        }
        val renderPad: (Int, KitPad) -> KitPad = { _, pad ->
            checkCancelled()
            if (pad.padIndex in activePadIndices) {
                pad.copy(pcm = DrumSynth.render(checkNotNull(pad.drumPatch), checkCancelled = checkCancelled))
            } else pad
        }
        return if (activePadIndices.size >= 4) AudioRenderWorkers.mapIndexed(prepared, renderPad) else prepared.mapIndexed(renderPad)
    }

    fun randomPatch(voice: DrumVoice, flavor: KitFlavor, random: Random): DrumPatch {
        val matching = pads(flavor).filter { it.patch.voice == voice }
        val patch = if (matching.isNotEmpty()) {
            matching[random.nextInt(matching.size)].patch
        } else {
            val fallbackStyle = flavor.baseStyle ?: if (flavor.rhythmModel == VaRhythmModel.TR909) {
                KitFlavor.HOUSE_909
            } else {
                KitFlavor.ELECTRO_808
            }
            // No 606 circuit exists for clap, shaker or generic percussion. A random
            // seed tagged TR606 would select an unrelated instrument in the renderer.
            if (flavor.rhythmModel == VaRhythmModel.TR606) {
                return VaPatchGenerator.randomPatch(voice, fallbackStyle, random)
            }
            return VaPatchGenerator.randomPatch(voice, fallbackStyle, random)
                .copy(
                    rhythmModel = flavor.rhythmModel,
                    bridgeMix = if (flavor.rhythmModel == VaRhythmModel.SDSV) 0f else 0.25f
                )
                .validated()
        }
        return when {
            flavor.rhythmModel == VaRhythmModel.SDSV -> voiceSdsV(patch, flavor, random)
            flavor.rhythmModel == VaRhythmModel.TR606 -> voiceTr606(patch, flavor, random)
            flavor.isFixedPreset -> patch
            else -> voicePatch(patch, flavor, random)
        }
    }

    private fun percMidpointHz(mode: PercMode): Float = when (mode) {
        PercMode.CONGA -> 265f
        PercMode.WOODBLOCK -> 605f
        PercMode.AGOGO -> 740f
    }

    private fun percMidpointDecayMs(mode: PercMode): Float = when (mode) {
        PercMode.CONGA -> 250f
        PercMode.WOODBLOCK -> 103f
        PercMode.AGOGO -> 192f
    }

    private fun sharedPitchScale(voice: DrumVoice, flavor: KitFlavor, random: Random): Float {
        val style = flavor.baseStyle?.let { VaPatchGenerator.randomPatch(voice, it, random) } ?: return 1f
        val nominalHz = if (voice == DrumVoice.PERC) percMidpointHz(style.percMode) else DrumPatch.default(voice).pitchHz
        return (1f + (style.pitchHz / nominalHz - 1f) * .34f).coerceIn(.82f, 1.20f)
    }

    private fun voicePatch(
        center: DrumPatch,
        flavor: KitFlavor,
        random: Random,
        sharedScaleOverride: Float? = null,
        slot: Int = 0
    ): DrumPatch {
        val style = flavor.baseStyle?.let { VaPatchGenerator.randomPatch(center.voice, it, random) }
        val reference = VaReference[flavor]
        val standard = DrumPatch.default(center.voice)
        val tr909 = flavor.rhythmModel == VaRhythmModel.TR909
        val tunable = center.voice == DrumVoice.TOM ||
            center.percMode == PercMode.CONGA ||
            (tr909 && center.voice in tunable909)
        val hasSnappy = center.voice == DrumVoice.SNARE
        val hasNoise = center.voice == DrumVoice.SNARE || center.voice == DrumVoice.CLAP ||
            center.voice == DrumVoice.CLOSED_HAT || center.voice == DrumVoice.OPEN_HAT ||
            center.voice == DrumVoice.SHAKER || center.voice == DrumVoice.CYMBAL
        val decayScale = style?.let {
            val nominalDecay = if (center.voice == DrumVoice.PERC) percMidpointDecayMs(it.percMode) else standard.decayMs
            val ratio = it.decayMs / nominalDecay
            (1f + (ratio - 1f) * 0.68f).coerceIn(.53f, 1.92f)
        } ?: 1f
        val pitchScale = sharedScaleOverride ?: if (style != null && (tunable ||
                center.voice == DrumVoice.KICK || center.voice == DrumVoice.SNARE ||
                center.voice == DrumVoice.RIMSHOT || center.voice == DrumVoice.COWBELL ||
                center.voice == DrumVoice.PERC)) {
            val nominalHz = if (center.voice == DrumVoice.PERC) percMidpointHz(style.percMode) else standard.pitchHz
            val strength = if (center.voice == DrumVoice.COWBELL) .28f
                else if (tunable) .34f else .18f
            (1f + (style.pitchHz / nominalHz - 1f) * strength).coerceIn(.82f, 1.20f)
        } else 1f
        val toneScale = if (style != null) {
            val strength = if (center.voice == DrumVoice.SNARE) .72f else .42f
            (1f + (style.toneHz / standard.toneHz - 1f) * strength).coerceIn(.62f, 1.38f)
        } else 1f
        val snappy = if (hasSnappy && style != null) {
            val wire = center.snareSnappy + .82f * (style.snareSnappy - .5f) + (reference?.snappyOffset() ?: 0f)
            if (tr909 && center.snareSnappy < .5f) wire.coerceIn(.15f, .43f) else wire.coerceIn(.20f, .98f)
        } else center.snareSnappy
        val click = if (tr909 && center.voice == DrumVoice.KICK && style != null) {
            center.clickLevel * (0.72f + 0.68f * style.transientPunch.coerceIn(0f, 1f))
        } else center.clickLevel
        val noise = if (hasNoise && style != null) {
            val strength = if (center.voice == DrumVoice.SNARE) .72f else .38f
            (center.noise + (style.noise - center.noise) * strength).coerceIn(0f, 1f)
        } else center.noise
        val noiseDecayMs = if (hasNoise && style != null) {
            // Transfer the style's noise/body proportion. Absolute style time would
            // apply the style duration twice when decayRatio scales both layers below.
            val centerDecay = if (center.noiseDecayMs > 0f) center.noiseDecayMs else center.decayMs
            val proportion = if (style.noiseDecayMs > 0f && style.decayMs > 0f) {
                (style.noiseDecayMs / style.decayMs).coerceIn(.45f, 1.65f)
            } else 1f
            val strength = if (hasSnappy) .68f else .52f
            centerDecay * (1f + (proportion - 1f) * strength)
        } else center.noiseDecayMs
        val attackMs = if (style != null) {
            (center.attackMs + (style.attackMs - center.attackMs) * .25f).coerceIn(.1f, 30f)
        } else center.attackMs
        val transientPunch = if (style != null) {
            (center.transientPunch + (style.transientPunch - center.transientPunch) * .32f).coerceIn(-1f, 1f)
        } else center.transientPunch
        val resonance = if (style != null) {
            (center.resonance + (style.resonance - center.resonance) * .30f).coerceIn(.5f, 8f)
        } else center.resonance
        val bellRatio = if (center.voice == DrumVoice.COWBELL && style != null) {
            (center.bellRatio + (style.bellRatio - center.bellRatio) * .78f).coerceIn(1f, 3f)
        } else center.bellRatio
        val bellDamping = if (center.voice == DrumVoice.COWBELL && style != null) {
            (center.bellDamping + (style.bellDamping - center.bellDamping) * .72f).coerceIn(0f, 1f)
        } else center.bellDamping
        val pitchDecayMs = if (style != null) {
            (center.pitchDecayMs + (style.pitchDecayMs - center.pitchDecayMs) * .35f).coerceIn(1f, 300f)
        } else center.pitchDecayMs
        val filterEnvSemi = if (style != null) {
            (center.filterEnvSemi + (style.filterEnvSemi - center.filterEnvSemi) * .46f).coerceIn(-36f, 48f)
        } else center.filterEnvSemi
        val filterDecayMs = if (style != null) {
            (center.filterDecayMs + (style.filterDecayMs - center.filterDecayMs) * .46f).coerceIn(4f, 600f)
        } else center.filterDecayMs
        val clapSpreadMs = if (center.voice == DrumVoice.CLAP && style != null) {
            (center.clapSpreadMs + (style.clapSpreadMs - center.clapSpreadMs) * .60f).coerceIn(4f, 28f)
        } else center.clapSpreadMs
        val noiseColorQ = if (style != null) {
            (center.noiseColorQ + (style.noiseColorQ - center.noiseColorQ) * .40f).coerceIn(0f, 6f)
        } else center.noiseColorQ
        val sweep = if (style != null) {
            (center.sweep + (style.sweep - center.sweep) * .42f).coerceIn(0f, 1f)
        } else center.sweep
        val isBodyVoice = center.voice == KICK || center.voice == SNARE || center.voice == TOM
        val driveBoost = if (isBodyVoice) {
            when (flavor) {
                KitFlavor.TR909_HARDCORE_909 -> 0.34f
                KitFlavor.TR909_INDUSTRIAL_EBM -> 0.24f
                KitFlavor.TR909_ACID_RAVE -> 0.16f
                KitFlavor.TR909_HARDGROOVE -> 0.14f
                KitFlavor.TR909_TECHNO_CLUB -> 0.12f
                else -> 0f
            }
        } else 0f
        val sweepBoost = if (isBodyVoice && driveBoost > 0f) 0.06f else 0f
        val pitchTolerance = random.between(.993, 1.007)
        val tuning = reference?.pitchScale(center, pitchScale) ?: pitchScale
        val pitch = if (center.voice == CLOSED_HAT || center.voice == OPEN_HAT) center.pitchHz
            else center.pitchHz * tuning * pitchTolerance
        // T95 snare IQRs are 37.66–50.54 ms (808) and 58.50–111.55 ms (909).
        // Keep one draw per patch and leave fixed machine presets alone.
        val jitter = when {
            reference == null || center.voice != DrumVoice.SNARE -> .06
            center.rhythmModel == VaRhythmModel.TR808 -> .045
            center.rhythmModel == VaRhythmModel.TR909 -> .078
            else -> .06
        }
        val decayRatio = (reference?.decayScale(center, decayScale, flavor) ?: decayScale) *
            random.between(1.0 - jitter, 1.0 + jitter)
        val toneRatio = toneScale * (reference?.toneScale(center) ?: 1f)
        val punch = if (center.voice == KICK) reference?.kickPunch() ?: 0f else 0f
        val patch = center.copy(
            rhythmModel = flavor.rhythmModel,
            pitchHz = pitch,
            decayMs = center.decayMs * decayRatio,
            noiseDecayMs = noiseDecayMs * decayRatio,
            noise = noise,
            toneHz = center.toneHz * toneRatio * random.between(.96, 1.04),
            sweep = (sweep + sweepBoost).coerceIn(0f, 1f),
            drive = (center.drive + driveBoost + if (style != null) style.drive * .24f else 0f).coerceIn(0f, 1f),
            attackMs = attackMs,
            transientPunch = transientPunch + punch,
            resonance = resonance,
            pitchDecayMs = pitchDecayMs,
            filterEnvSemi = filterEnvSemi,
            filterDecayMs = filterDecayMs,
            clapSpreadMs = clapSpreadMs,
            noiseColorQ = noiseColorQ,
            bellRatio = bellRatio,
            bellDamping = bellDamping,
            analogDrift = if (style != null) maxOf(center.analogDrift, style.analogDrift * .45f) else center.analogDrift,
            vintageMode = if (style != null && style.vintageMode != VintageMode.CLEAN_16BIT) style.vintageMode else center.vintageMode,
            driveCharacter = style?.driveCharacter ?: center.driveCharacter,
            snareSnappy = snappy,
            clickLevel = click,
            seed = random.nextInt(1, Int.MAX_VALUE)
        ).validated()
        if (!SynthesisRenderProfile.current.expressive) return patch
        val voiced = patch.varyVaStrike(slot, factory = style == null)
        if (style == null) return voiced
        // Residual duration correction after machine and genre voicing, never on factory banks.
        // Preserve pre-adjustment duration where the reference distance increased.
        val preserveLength = (flavor == KitFlavor.TR808_AFROBEATS && center.voice == DrumVoice.OPEN_HAT) ||
            (flavor == KitFlavor.TR808_BOOM_BAP && center.voice == DrumVoice.OPEN_HAT) ||
            (flavor == KitFlavor.TR808_ELECTRO_808 && center.voice == DrumVoice.SHAKER) ||
            (flavor == KitFlavor.TR808_NEO_SOUL && center.voice == DrumVoice.OPEN_HAT) ||
            (flavor == KitFlavor.TR909_BREAKS && center.voice == DrumVoice.KICK) ||
            (flavor == KitFlavor.TR909_DISCO_BOOGIE && center.voice == DrumVoice.CLAP) ||
            (flavor == KitFlavor.TR909_INDUSTRIAL_EBM && center.voice == DrumVoice.CLAP) ||
            (flavor == KitFlavor.TR909_JERSEY_CLUB && center.voice == DrumVoice.CLOSED_HAT)
        if (preserveLength) return voiced
        val duration = when (center.voice) {
            KICK -> if (tr909) .96f else .90f
            // Machine T95 medians in docs/machine-envelopes.csv. Small trims only,
            // since style and circuit have already shaped the envelope.
            TOM -> if (tr909) 1.04f else 1.01f
            OPEN_HAT -> if (tr909) .98f else .88f
            RIMSHOT, SHAKER -> if (tr909) 1.04f else 1.10f
            CLAP -> if (tr909) .95f else 1f
            CLOSED_HAT -> if (tr909) 1.03f else 1.01f
            else -> 1f
        }
        return voiced.copy(decayMs = voiced.decayMs * duration,
            noiseDecayMs = voiced.noiseDecayMs * duration).validated()
    }

    private fun Random.between(min: Double, max: Double): Float = nextDouble(min, max).toFloat()

    private val tunable909 = setOf(DrumVoice.KICK, DrumVoice.SNARE, DrumVoice.CYMBAL)
}
