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
internal object VaRhythmKits {
    private data class Pad(val name: String, val patch: DrumPatch, val choke: Int = 0)

    private fun pad(
        name: String, voice: DrumVoice, pitch: Float, decay: Float, tone: Float,
        sweep: Float = 0f, noise: Float = 0f, bridge: Float = 0f, choke: Int = 0
    ): Pad = Pad(name, DrumPatch(
        voice, pitch, decay, sweep, noise, tone,
        attackMs = 0.25f, level = 0.84f, resonance = 0.71f, bridgeMix = bridge,
        driveCharacter = DriveCharacter.CLEAN
    ), choke)

    private fun conga(name: String, pitch: Float, decay: Float): Pad =
        pad(name, DrumVoice.PERC, pitch, decay, 2400f, sweep = .08f, bridge = 0.94f).let {
            it.copy(patch = it.patch.copy(percMode = PercMode.CONGA))
        }

    // Calibrated to real TR-808 hardware measurements (pure scalar circuit/envelope parameters, 0 samples)
    private val tr808 = listOf(
        conga("Low Conga", 221f, 77f),
        conga("Mid Conga", 334f, 40f),
        pad("Bass Drum", KICK, 52.5f, 185f, 1250f, .22f, bridge = .92f).let {
            it.copy(patch = it.patch.copy(pitchDecayMs = 20f))
        },
        pad("Snare Drum", SNARE, 175f, 35f, 9600f, .03f, .88f, .86f).let {
            it.copy(patch = it.patch.copy(noiseDecayMs = 28f, snareSnappy = .62f))
        },
        pad("Closed Hat", CLOSED_HAT, 360f, 21f, 16600f, choke = ChokeGroups.HATS),
        pad("Maracas", SHAKER, 10500f, 20f, 16800f, noise = .95f),
        pad("Open Hat", OPEN_HAT, 360f, 185f, 15200f, choke = ChokeGroups.HATS),
        pad("Rim Shot", RIMSHOT, 445f, 20f, 7600f, noise = .035f, bridge = .92f),
        pad("Hand Clap", CLAP, 350f, 42f, 7600f, noise = .95f).let {
            it.copy(patch = it.patch.copy(clapSpreadMs = 12.8f, noiseDecayMs = 31f))
        },
        tom808("Low Tom", 94f, 92f, 1650f),
        tom808("High Tom", 202f, 45f, 2600f),
        pad("Cowbell", COWBELL, 541f, 55f, 6800f).let {
            it.copy(patch = it.patch.copy(bellRatio = 818f / 541f))
        },
        conga("High Conga", 431f, 38f),
        pad("Clave", PERC, 841f, 20f, 6400f, bridge = .82f),
        tom808("Mid Tom", 158f, 58f, 2100f),
        pad("Cymbal", CYMBAL, 4200f, 145f, 15200f)
    )

    private fun tom808(name: String, pitch: Float, decay: Float, tone: Float): Pad =
        pad(name, TOM, pitch, decay, tone, sweep = .12f, noise = .018f, bridge = .94f).let {
            it.copy(patch = it.patch.copy(pitchDecayMs = 16f, noiseDecayMs = decay * 0.55f))
        }

    private fun kick909(name: String, pitch: Float, decay: Float, click: Float): Pad =
        pad(name, KICK, pitch, decay, 3600f, .72f, .10f, choke = ChokeGroups.BASS).let {
            it.copy(patch = it.patch.copy(
                pitchDecayMs = 17f, clickType = Sub808Click.ANALOG_TICK, clickLevel = click,
                drive = 0.14f, transientPunch = .18f
            ))
        }

    // Calibrated to 64 real TR-909 hardware measurements (pure scalar circuit/envelope parameters, 0 samples)
    private val tr909 = listOf(
        kick909("Long Bass Drum", 54f, 92f, .28f),
        kick909("Short Bass Drum", 57f, 40f, .44f),
        kick909("Bass Drum", 54f, 62f, .38f),
        pad("Snare Drum", SNARE, 178f, 44f, 11400f, .44f, .94f).let {
            it.copy(patch = it.patch.copy(pitchDecayMs = 7f, noiseDecayMs = 46f, snareSnappy = .76f))
        },
        pad("Closed Hat", CLOSED_HAT, 360f, 36f, 16800f, choke = ChokeGroups.HATS),
        pad("Tight Closed Hat", CLOSED_HAT, 360f, 24f, 16400f, choke = ChokeGroups.HATS),
        pad("Open Hat", OPEN_HAT, 360f, 115f, 16800f, choke = ChokeGroups.HATS),
        pad("Rim Shot", RIMSHOT, 215f, 20f, 2600f, noise = .030f),
        pad("Hand Clap", CLAP, 315f, 48f, 8800f, noise = .96f).let {
            it.copy(patch = it.patch.copy(clapSpreadMs = 9.8f, noiseDecayMs = 36f))
        },
        pad("Low Tom", TOM, 102f, 82f, 1850f, .22f, .14f),
        pad("High Tom", TOM, 170f, 62f, 2600f, .26f, .14f),
        pad("Ride", CYMBAL, 4200f, 295f, 15800f).let {
            it.copy(patch = it.patch.copy(articulation = VoiceArticulation.RIDE))
        },
        pad("Soft Snare", SNARE, 175f, 28f, 8600f, .38f, .82f).let {
            it.copy(patch = it.patch.copy(pitchDecayMs = 7f, noiseDecayMs = 34f, snareSnappy = .48f, level = .57f))
        },
        pad("Mid Tom", TOM, 132f, 68f, 2200f, .24f, .14f),
        pad("Soft Rim Shot", RIMSHOT, 215f, 20f, 2200f, noise = .024f).let {
            it.copy(patch = it.patch.copy(level = .57f))
        },
        pad("Crash", CYMBAL, 4400f, 350f, 14800f)
    )

    private fun pads(model: VaRhythmModel): List<Pad> = when (model) {
        VaRhythmModel.TR808 -> tr808
        VaRhythmModel.TR909 -> tr909
        VaRhythmModel.VA -> error("No dedicated voice layout for VA")
    }

    fun generate(
        flavor: KitFlavor,
        random: Random,
        activePadIndices: Set<Int>,
        checkCancelled: () -> Unit
    ): List<KitPad> {
        val pads = pads(flavor.rhythmModel).mapIndexed { index, pad ->
            checkCancelled()
            KitPad(index, pad.name, ShortArray(0), pad.choke, drumPatch = voicePatch(pad.patch, flavor, random))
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
        val patch = pads(flavor.rhythmModel).firstOrNull { it.patch.voice == voice }?.patch
            ?: run {
                val fallbackStyle = if (flavor.rhythmModel == VaRhythmModel.TR909) {
                    KitFlavor.HOUSE_909
                } else {
                    KitFlavor.ELECTRO_808
                }
                VaPatchGenerator.randomPatch(voice, fallbackStyle, random)
                    .copy(rhythmModel = flavor.rhythmModel)
                    .validated()
            }
        return voicePatch(patch, flavor, random)
    }

    private fun voicePatch(center: DrumPatch, flavor: KitFlavor, random: Random): DrumPatch {
        val style = flavor.baseStyle?.let { VaPatchGenerator.randomPatch(center.voice, it, random) }
        val standard = DrumPatch.default(center.voice)
        val tr909 = flavor.rhythmModel == VaRhythmModel.TR909
        val tunable = center.voice == DrumVoice.TOM || (tr909 && center.voice in tunable909)
        val hasSnappy = center.voice == DrumVoice.SNARE
        val hasTone = hasSnappy || center.voice == DrumVoice.CYMBAL || center.voice == DrumVoice.KICK
        val decayScale = style?.let {
            val ratio = it.decayMs / standard.decayMs
            (1f + (ratio - 1f) * 0.68f).coerceIn(.53f, 1.92f)
        } ?: 1f
        val pitchScale = if (tunable && style != null) {
            (1f + (style.pitchHz / standard.pitchHz - 1f) * .34f).coerceIn(.82f, 1.20f)
        } else 1f
        val toneScale = if (hasTone && style != null) {
            (1f + (style.toneHz / standard.toneHz - 1f) * .48f).coerceIn(.68f, 1.28f)
        } else 1f
        val snappy = if (hasSnappy && style != null) {
            (center.snareSnappy + .44f * (style.snareSnappy - .5f)).coerceIn(.28f, .94f)
        } else center.snareSnappy
        val click = if (tr909 && center.voice == DrumVoice.KICK && style != null) {
            center.clickLevel * (0.72f + 0.68f * style.transientPunch.coerceIn(0f, 1f))
        } else center.clickLevel
        val pitchTolerance = random.between(.993, 1.007)
        val pitch = if (center.voice == CLOSED_HAT || center.voice == OPEN_HAT) center.pitchHz
            else center.pitchHz * pitchScale * pitchTolerance
        val decayRatio = decayScale * random.between(.94, 1.06)
        return center.copy(
            rhythmModel = flavor.rhythmModel,
            pitchHz = pitch,
            decayMs = center.decayMs * decayRatio,
            noiseDecayMs = center.noiseDecayMs * decayRatio,
            toneHz = center.toneHz * toneScale * random.between(.96, 1.04),
            snareSnappy = snappy,
            clickLevel = click,
            seed = random.nextInt()
        ).validated()
    }

    private fun Random.between(min: Double, max: Double): Float = nextDouble(min, max).toFloat()

    private val tunable909 = setOf(DrumVoice.KICK, DrumVoice.SNARE, DrumVoice.CYMBAL)
}
