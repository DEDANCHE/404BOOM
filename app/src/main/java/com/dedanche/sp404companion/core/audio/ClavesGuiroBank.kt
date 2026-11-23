package com.dedanche.sp404companion.core.audio

import kotlin.random.Random

internal object ClavesGuiroBank {
    const val TAB = 23
    const val BPM = 112
    const val LABEL = "CLAVES / GÜIRO"
    private const val CLAVE_COUNT = 8

    val claveArticulations = listOf(
        HandPercArticulation.OPEN, HandPercArticulation.SLAP, HandPercArticulation.MUFFLED
    )

    private data class Stroke(
        val name: String,
        val pitchHz: Float,
        val durationMs: Float,
        val toneHz: Float,
        val attack: Float,
        val articulation: HandPercArticulation,
        val ridgeDensity: Float = 0.55f
    )

    private val strokes = listOf(
        Stroke("Clave Low", 1040f, 98f, 7300f, 0.66f, HandPercArticulation.OPEN),
        Stroke("Clave Mid", 1380f, 93f, 8700f, 0.72f, HandPercArticulation.OPEN),
        Stroke("Clave High", 1760f, 79f, 10500f, 0.77f, HandPercArticulation.OPEN),
        Stroke("Clave Thin", 2210f, 68f, 12300f, 0.84f, HandPercArticulation.OPEN),
        Stroke("Clave Muted", 1260f, 86f, 5400f, 0.51f, HandPercArticulation.MUFFLED),
        Stroke("Clave Ghost", 1620f, 76f, 6900f, 0.39f, HandPercArticulation.MUFFLED),
        Stroke("Clave Rim", 1510f, 77f, 9800f, 0.88f, HandPercArticulation.SLAP),
        Stroke("Clave Accent", 1970f, 84f, 11200f, 0.94f, HandPercArticulation.SLAP),
        Stroke("Guiro Short", 1220f, 115f, 8900f, 0.64f, HandPercArticulation.SCRAPE, 0.65f),
        Stroke("Guiro Long", 1150f, 325f, 8400f, 0.59f, HandPercArticulation.SCRAPE, 0.65f),
        Stroke("Guiro Slow", 1030f, 240f, 6600f, 0.67f, HandPercArticulation.SCRAPE, 0.24f),
        Stroke("Guiro Fast", 1560f, 145f, 10800f, 0.76f, HandPercArticulation.SCRAPE, 0.96f),
        Stroke("Guiro Soft", 1130f, 180f, 5400f, 0.33f, HandPercArticulation.SCRAPE, 0.43f),
        Stroke("Guiro Rough", 1270f, 285f, 7700f, 0.88f, HandPercArticulation.SCRAPE, 0.36f),
        Stroke("Guiro Bright", 1690f, 205f, 12300f, 0.70f, HandPercArticulation.SCRAPE, 0.81f),
        Stroke("Guiro Accent", 1490f, 165f, 10100f, 0.95f, HandPercArticulation.SCRAPE, 0.86f)
    )

    fun acceptsPatch(index: Int, patch: HandPercPatch?): Boolean {
        if (patch == null) return false
        return when (index) {
            in 0 until CLAVE_COUNT -> patch.body == HandPercBody.CLAVE_WOOD && patch.articulation in claveArticulations
            in CLAVE_COUNT until strokes.size -> patch.body == HandPercBody.SHAKER_GUIRO && patch.articulation == HandPercArticulation.SCRAPE
            else -> false
        }
    }

    fun generate(
        random: Random,
        activePadIndices: Set<Int>,
        checkCancelled: () -> Unit = {}
    ): List<KitPad> {
        val checked = percussionCancellation(checkCancelled)
        val templatePads = strokes.mapIndexed { index, stroke ->
            checked()
            val isClave = index < CLAVE_COUNT
            val patch = HandPercPatch(
                body = if (isClave) HandPercBody.CLAVE_WOOD else HandPercBody.SHAKER_GUIRO,
                articulation = stroke.articulation,
                carrierHz = stroke.pitchHz * random.nextDouble(0.97, 1.03).toFloat(),
                decayMs = stroke.durationMs * random.nextDouble(0.92, 1.08).toFloat(),
                cavityHz = stroke.pitchHz * 0.43f,
                cavityMix = if (isClave) 0.38f else 0.18f,
                squeezeSemi = 0f,
                slapSnap = stroke.attack,
                beadDensity = stroke.ridgeDensity,
                toneHz = stroke.toneHz,
                drive = 0.12f,
                level = 0.62f + stroke.attack * 0.32f,
                seed = random.nextInt()
            ).validated()
            KitPad(index, stroke.name, ShortArray(0), percPatch = patch)
        }
        val renderPad: (Int, KitPad) -> KitPad = { index, pad ->
            checked()
            if (index in activePadIndices) {
                pad.copy(pcm = HandPercSynth.render(pad.percPatch!!, checkCancelled = checked))
            } else {
                pad
            }
        }
        val activeCount = templatePads.count { it.padIndex in activePadIndices }
        return if (activeCount >= 4) AudioRenderWorkers.mapIndexed(templatePads, renderPad) else templatePads.mapIndexed(renderPad)
    }
}
