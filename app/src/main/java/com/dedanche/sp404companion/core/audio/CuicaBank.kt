package com.dedanche.sp404companion.core.audio

import kotlin.random.Random

/** Sixteen cuíca strokes in four rows: open, short, rising and falling. */
internal object CuicaBank {
    const val TAB = 22
    const val BPM = 132
    const val LABEL = "CUÍCA"

    private data class Stroke(
        val name: String,
        val pitchHz: Float,
        val durationMs: Float,
        val bend: Float,
        val grip: Float,
        val toneHz: Float
    )

    private val strokes = listOf(
        Stroke("Open Bass", 155f, 310f, 0f, 0.38f, 4400f),
        Stroke("Open Low", 192f, 280f, 0f, 0.45f, 4800f),
        Stroke("Open Mid", 238f, 260f, 0f, 0.50f, 5400f),
        Stroke("Open High", 300f, 235f, 0f, 0.56f, 5900f),
        Stroke("Soft Ghost", 174f, 105f, 0f, 0.23f, 3400f),
        Stroke("Dry Chuck", 212f, 92f, 0f, 0.64f, 4400f),
        Stroke("Nasal Nip", 273f, 125f, 2f, 0.67f, 6300f),
        Stroke("High Chirp", 337f, 90f, 4f, 0.76f, 6800f),
        Stroke("Low Rise", 162f, 360f, 5f, 0.44f, 4400f),
        Stroke("Samba Whoop", 202f, 320f, 9f, 0.53f, 5200f),
        Stroke("High Squeeze", 249f, 270f, 12f, 0.65f, 6200f),
        Stroke("Sharp Squeal", 295f, 205f, 15f, 0.78f, 6900f),
        Stroke("Low Release", 190f, 420f, -4f, 0.34f, 3900f),
        Stroke("Falling Moan", 237f, 390f, -7f, 0.45f, 4800f),
        Stroke("Nasal Fall", 294f, 320f, -10f, 0.60f, 5600f),
        Stroke("Long Gliss", 350f, 505f, -13f, 0.68f, 6500f)
    )

    fun generate(
        random: Random,
        activePadIndices: Set<Int>,
        checkCancelled: () -> Unit = {}
    ): List<KitPad> {
        val pads = strokes.mapIndexed { index, stroke ->
            checkCancelled()
            val patch = HandPercPatch(
                body = HandPercBody.CUICA,
                articulation = if (stroke.bend == 0f) HandPercArticulation.OPEN else HandPercArticulation.SQUEEZE_BEND,
                carrierHz = stroke.pitchHz * random.nextDouble(0.97, 1.03).toFloat(),
                decayMs = stroke.durationMs * random.nextDouble(0.92, 1.08).toFloat(),
                cavityHz = stroke.pitchHz * 0.86f,
                cavityMix = 0.46f,
                squeezeSemi = stroke.bend,
                slapSnap = stroke.grip,
                toneHz = stroke.toneHz,
                drive = 0.12f,
                level = if (index == 4) 0.66f else 0.90f,
                seed = random.nextInt()
            ).validated()
            KitPad(index, stroke.name, ShortArray(0), percPatch = patch)
        }
        val renderPad: (Int, KitPad) -> KitPad = { index, pad ->
            checkCancelled()
            if (index in activePadIndices) {
                pad.copy(pcm = HandPercSynth.render(checkNotNull(pad.percPatch), checkCancelled = checkCancelled))
            } else {
                pad
            }
        }
        return if (pads.count { it.padIndex in activePadIndices } >= 4) {
            AudioRenderWorkers.mapIndexed(pads, renderPad)
        } else {
            pads.mapIndexed(renderPad)
        }
    }
}
