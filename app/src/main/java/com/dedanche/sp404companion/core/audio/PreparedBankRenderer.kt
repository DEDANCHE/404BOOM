package com.dedanche.sp404companion.core.audio

// Relative work estimate only. A fixed per-frame cost remains even with very few partials.
internal fun KitPad.modalAdditiveCost(): Float {
    modalPatch?.let {
        val heavy = it.driveCharacter == DriveCharacter.WAVEFOLD && it.drive.toDouble() > 0.35
        return it.decayMs * (if (heavy) 2 else 1)
    }
    val patch = requireNotNull(additivePatch)
    val heavy = patch.driveCharacter == DriveCharacter.WAVEFOLD && patch.drive.toDouble() > 0.30
    val duration = maxOf(patch.decayMs + patch.partialBloomMs, if (patch.noiseMix > 0f) patch.noiseDecayMs else 0f)
    return duration * (12 + patch.partialCount) / 30f * (if (heavy) 2 else 1)
}

/** Schedule after seeded patch creation. Only the work queue changes order, never the pad layout. */
internal fun renderPreparedBank(
    pads: List<KitPad>,
    active: Set<Int>,
    checked: () -> Unit,
    render: (KitPad) -> ShortArray
): List<KitPad> {
    checked()
    if (active.isEmpty()) return pads
    val indices = pads.indices.filter { pads[it].padIndex in active }
    if (indices.isEmpty()) return pads
    val result = pads.toMutableList()
    if (indices.size < 4) {
        for (i in indices) {
            checked()
            result[i] = pads[i].copy(pcm = render(pads[i]))
        }
    } else {
        // Keep the full queue length so partial rolls retain the existing worker budget.
        val queue = indices.sortedByDescending { pads[it].modalAdditiveCost() } +
            pads.indices.filterNot { pads[it].padIndex in active }
        val rendered = AudioRenderWorkers.mapIndexed(queue) { position, i ->
            checked()
            if (position < indices.size) pads[i].copy(pcm = render(pads[i])) else pads[i]
        }
        for (position in queue.indices) result[queue[position]] = rendered[position]
    }
    checked()
    return result
}
