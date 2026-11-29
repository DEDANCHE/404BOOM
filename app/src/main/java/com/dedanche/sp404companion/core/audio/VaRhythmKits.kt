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
        pad(name, DrumVoice.PERC, pitch, decay, 3200f, sweep = .12f, bridge = 0.83f).let {
            it.copy(patch = it.patch.copy(percMode = PercMode.CONGA))
        }

    private val tr808 = listOf(
        conga("Low Conga", 199f, 117f),
        conga("Mid Conga", 279f, 63f),
        pad("Bass Drum", KICK, 50f, 335f, 2200f, .24f, bridge = .92f).let {
            it.copy(patch = it.patch.copy(pitchDecayMs = 22f))
        },
        pad("Snare Drum", SNARE, 172f, 52f, 10300f, .05f, .88f, .84f).let {
            it.copy(patch = it.patch.copy(noiseDecayMs = 44f, snareSnappy = .60f))
        },
        pad("Closed Hat", CLOSED_HAT, 360f, 21f, 16600f, choke = ChokeGroups.HATS),
        pad("Maracas", SHAKER, 10300f, 20f, 14900f, noise = .95f),
        pad("Open Hat", OPEN_HAT, 360f, 211f, 14800f, choke = ChokeGroups.HATS),
        pad("Rim Shot", RIMSHOT, 473f, 20f, 8900f, noise = .045f, bridge = .85f),
        pad("Hand Clap", CLAP, 350f, 66f, 6800f, noise = .95f).let {
            it.copy(patch = it.patch.copy(clapSpreadMs = 13.2f, noiseDecayMs = 43f))
        },
        tom808("Low Tom", 88f, 139f, 4200f),
        tom808("High Tom", 185f, 65f, 5100f),
        pad("Cowbell", COWBELL, 540f, 49f, 9600f).let {
            it.copy(patch = it.patch.copy(bellRatio = 800f / 540f))
        },
        conga("High Conga", 407f, 51f),
        pad("Clave", PERC, 790f, 24f, 7200f, bridge = .70f),
        tom808("Mid Tom", 134f, 89f, 4600f),
        pad("Cymbal", CYMBAL, 4200f, 280f, 13700f)
    )

    private fun tom808(name: String, pitch: Float, decay: Float, tone: Float): Pad =
        pad(name, TOM, pitch, decay, tone, sweep = .15f, noise = .075f, bridge = .86f).let {
            it.copy(patch = it.patch.copy(pitchDecayMs = 18f, noiseDecayMs = decay * 1.14f))
        }

    private fun kick909(name: String, pitch: Float, decay: Float, click: Float): Pad =
        pad(name, KICK, pitch, decay, 5300f, .81f, .15f, choke = ChokeGroups.BASS).let {
            it.copy(patch = it.patch.copy(
                pitchDecayMs = 17f, clickType = Sub808Click.ANALOG_TICK, clickLevel = click, transientPunch = .14f
            ))
        }

    private val tr909 = listOf(
        kick909("Long Bass Drum", 50f, 109f, .15f),
        kick909("Short Bass Drum", 54f, 53f, .29f),
        kick909("Bass Drum", 51f, 72f, .25f),
        pad("Snare Drum", SNARE, 176f, 70f, 11200f, .54f, .95f).let {
            it.copy(patch = it.patch.copy(pitchDecayMs = 7f, noiseDecayMs = 74f, snareSnappy = .80f))
        },
        pad("Closed Hat", CLOSED_HAT, 360f, 55f, 14200f, choke = ChokeGroups.HATS),
        pad("Tight Closed Hat", CLOSED_HAT, 360f, 17f, 13300f, choke = ChokeGroups.HATS),
        pad("Open Hat", OPEN_HAT, 360f, 212f, 14400f, choke = ChokeGroups.HATS),
        pad("Rim Shot", RIMSHOT, 220f, 20f, 9500f, noise = .07f),
        pad("Hand Clap", CLAP, 315f, 62f, 7400f, noise = .96f).let {
            it.copy(patch = it.patch.copy(clapSpreadMs = 10f, noiseDecayMs = 55f))
        },
        pad("Low Tom", TOM, 95f, 120f, 5600f, .50f, .22f),
        pad("High Tom", TOM, 142f, 80f, 6800f, .55f, .22f),
        pad("Ride", CYMBAL, 4200f, 410f, 15800f).let {
            it.copy(patch = it.patch.copy(articulation = VoiceArticulation.RIDE))
        },
        pad("Soft Snare", SNARE, 175f, 38f, 8700f, .43f, .83f).let {
            it.copy(patch = it.patch.copy(pitchDecayMs = 7f, noiseDecayMs = 49f, snareSnappy = .51f, level = .57f))
        },
        pad("Mid Tom", TOM, 120f, 82f, 6300f, .53f, .22f),
        pad("Soft Rim Shot", RIMSHOT, 220f, 20f, 8200f, noise = .06f).let {
            it.copy(patch = it.patch.copy(level = .57f))
        },
        pad("Crash", CYMBAL, 4400f, 543f, 15100f)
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
            ?: return VaPatchGenerator.randomPatch(voice, flavor.baseStyle ?: KitFlavor.ELECTRO_808, random)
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
