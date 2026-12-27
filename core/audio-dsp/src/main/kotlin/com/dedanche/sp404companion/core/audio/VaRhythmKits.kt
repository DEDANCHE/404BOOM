package com.dedanche.sp404companion.core.audio

import com.dedanche.sp404companion.core.audio.DrumVoice.*
import kotlin.random.Random

enum class VaRhythmModel(val label: String) {
    VA("VA"), TR808("8X8"), TR909("9X9")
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
        pad("Tight Closed Hat", CLOSED_HAT, 360f, 11f, 15200f, choke = ChokeGroups.HATS),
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

    private fun pads(flavor: KitFlavor): List<Pad> = when {
        flavor == KitFlavor.TR808_CLASSIC -> tr808
        flavor == KitFlavor.TR808_SHORT -> tr808Short
        flavor.rhythmModel == VaRhythmModel.TR808 -> tr808Factory
        flavor == KitFlavor.TR909_CLASSIC -> tr909
        flavor.rhythmModel == VaRhythmModel.TR909 -> tr909Factory
        else -> error("No dedicated voice layout for VA")
    }

    fun generate(
        flavor: KitFlavor,
        random: Random,
        activePadIndices: Set<Int>,
        checkCancelled: () -> Unit
    ): List<KitPad> {
        val sharedTomScale = sharedPitchScale(DrumVoice.TOM, flavor, random)
        val sharedCongaScale = sharedPitchScale(DrumVoice.PERC, flavor, random)
        val pads = pads(flavor).mapIndexed { index, pad ->
            checkCancelled()
            val patch = if (flavor.isFixedPreset) pad.patch else {
                val fixedScale = when {
                    pad.patch.voice == DrumVoice.TOM -> sharedTomScale
                    pad.patch.percMode == PercMode.CONGA -> sharedCongaScale
                    else -> null
                }
                voicePatch(pad.patch, flavor, random, fixedScale, index)
            }
            KitPad(index, pad.name, ShortArray(0), pad.choke, drumPatch = patch)
        }
        val renderPad: (Int, KitPad) -> KitPad = { _, pad ->
            checkCancelled()
            if (pad.padIndex in activePadIndices) {
                pad.copy(pcm = DrumSynth.render(checkNotNull(pad.drumPatch), checkCancelled = checkCancelled))
            } else pad
        }
        return if (activePadIndices.size >= 4) AudioRenderWorkers.mapIndexed(pads, renderPad) else pads.mapIndexed(renderPad)
    }

    fun randomPatch(voice: DrumVoice, flavor: KitFlavor, random: Random): DrumPatch {
        val matching = pads(flavor).filter { it.patch.voice == voice }
        val patch = if (matching.isNotEmpty()) {
            matching[random.nextInt(matching.size)].patch
        } else {
            val fallbackStyle = if (flavor.rhythmModel == VaRhythmModel.TR909) {
                KitFlavor.HOUSE_909
            } else {
                KitFlavor.ELECTRO_808
            }
            VaPatchGenerator.randomPatch(voice, fallbackStyle, random)
                .copy(rhythmModel = flavor.rhythmModel)
                .validated()
        }
        return if (flavor.isFixedPreset) patch else voicePatch(patch, flavor, random)
    }

    private fun sharedPitchScale(voice: DrumVoice, flavor: KitFlavor, random: Random): Float {
        val style = flavor.baseStyle?.let { VaPatchGenerator.randomPatch(voice, it, random) } ?: return 1f
        val standard = DrumPatch.default(voice)
        return (1f + (style.pitchHz / standard.pitchHz - 1f) * .34f).coerceIn(.82f, 1.20f)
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
        val hasNoise = center.voice in setOf(
            DrumVoice.SNARE, DrumVoice.CLAP, DrumVoice.CLOSED_HAT,
            DrumVoice.OPEN_HAT, DrumVoice.SHAKER, DrumVoice.CYMBAL
        )
        val decayScale = style?.let {
            val ratio = it.decayMs / standard.decayMs
            (1f + (ratio - 1f) * 0.68f).coerceIn(.53f, 1.92f)
        } ?: 1f
        val pitchScale = sharedScaleOverride ?: if (style != null && (tunable ||
                center.voice in setOf(DrumVoice.KICK, DrumVoice.SNARE, DrumVoice.RIMSHOT,
                    DrumVoice.COWBELL, DrumVoice.PERC))) {
            val strength = if (center.voice == DrumVoice.COWBELL) .28f
                else if (tunable) .34f else .18f
            (1f + (style.pitchHz / standard.pitchHz - 1f) * strength).coerceIn(.82f, 1.20f)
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
            (center.filterDecayMs + (style.filterDecayMs - center.filterDecayMs) * .46f).coerceIn(5f, 800f)
        } else center.filterDecayMs
        val clapSpreadMs = if (center.voice == DrumVoice.CLAP && style != null) {
            (center.clapSpreadMs + (style.clapSpreadMs - center.clapSpreadMs) * .60f).coerceIn(4f, 32f)
        } else center.clapSpreadMs
        val noiseColorQ = if (style != null) {
            (center.noiseColorQ + (style.noiseColorQ - center.noiseColorQ) * .40f).coerceIn(0f, 6f)
        } else center.noiseColorQ
        val sweep = if (style != null) {
            (center.sweep + (style.sweep - center.sweep) * .42f).coerceIn(0f, 1f)
        } else center.sweep
        val aggressive909 = flavor in setOf(
            KitFlavor.TR909_TECHNO_CLUB,
            KitFlavor.TR909_ACID_RAVE,
            KitFlavor.TR909_INDUSTRIAL_EBM
        )
        val driveBoost = if (aggressive909 && center.voice in setOf(KICK, SNARE, TOM)) {
            when (flavor) {
                KitFlavor.TR909_INDUSTRIAL_EBM -> 0.24f
                KitFlavor.TR909_ACID_RAVE -> 0.16f
                else -> 0.12f
            }
        } else 0f
        val sweepBoost = if (aggressive909 && center.voice in setOf(KICK, SNARE, TOM)) 0.06f else 0f
        val pitchTolerance = random.between(.993, 1.007)
        val tuning = reference?.pitchScale(center, pitchScale) ?: pitchScale
        val pitch = if (center.voice == CLOSED_HAT || center.voice == OPEN_HAT) center.pitchHz
            else center.pitchHz * tuning * pitchTolerance
        val decayRatio = (reference?.decayScale(center, decayScale, flavor) ?: decayScale) * random.between(.94, 1.06)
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
            seed = random.nextInt()
        ).validated()
        return if (SynthesisRenderProfile.current.expressive) patch.varyVaStrike(slot) else patch
    }

    private fun Random.between(min: Double, max: Double): Float = nextDouble(min, max).toFloat()

    private val tunable909 = setOf(DrumVoice.KICK, DrumVoice.SNARE, DrumVoice.CYMBAL)
}
