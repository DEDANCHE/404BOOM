package com.dedanche.sp404companion.core.audio

import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.tanh

internal fun MalletBarPatch.strikeColor(): MalletBarPatch = when (articulation) {
    MalletArticulation.SOFT -> copy(
        malletHardness = malletHardness * .48f, toneHz = toneHz * .69f,
        strikePosition = .5f * strikePosition + .24f, level = level * .78f
    ).validated()
    MalletArticulation.HARD -> copy(
        malletHardness = .52f + .48f * malletHardness, toneHz = toneHz * 1.28f,
        strikePosition = strikePosition * .82f, level = level * 1.1f
    ).validated()
    MalletArticulation.MUTE -> copy(
        decayMs = decayMs * .42f, resonatorMix = resonatorMix * .38f,
        buzzAmount = buzzAmount * .45f, woodDamping = .54f + .4f * woodDamping,
        toneHz = toneHz * .8f
    ).validated()
    else -> this
}

// Reuse alternating hands for the tremolo. Timing stays fixed across preview velocity layers.
internal fun renderMalletPhrase(
    p: MalletBarPatch, rate: Int, checked: () -> Unit, hit: (MalletBarPatch) -> ShortArray
): ShortArray {
    val tremolo = p.articulation == MalletArticulation.TREMOLO
    val gliss = p.articulation == MalletArticulation.GLISS
    val times = when {
        tremolo -> intArrayOf(0, 76, 148, 221, 291, 358, 426, 496, 570, 648, 730, 816)
        gliss -> intArrayOf(0, 64, 122, 176, 226)
        else -> intArrayOf(0, 26)
    }
    val start = IntArray(times.size) { times[it] * rate / 1000 }
    val limit = MalletBarSynth.frameBudget(rate, Int.MAX_VALUE)
    val strikes = arrayOfNulls<FloatArray>(if (tremolo) 3 else times.size)
    var length = 0
    for (i in start.indices) {
        if (start[i] >= limit) break
        checked()
        val key = if (tremolo) (if (i == start.lastIndex) 2 else i % 2) else i
        val samples = strikes[key] ?: run {
            val ratio = if (gliss && i > 0) 2f.pow(p.glissSteps[i - 1] / 12f) else 1f
            val grace = !gliss && !tremolo && i == 0
            val bar = p.copy(
                articulation = MalletArticulation.SINGLE,
                fundamentalHz = p.fundamentalHz * ratio,
                lowerBarHz = p.lowerBarHz * ratio, upperBarHz = p.upperBarHz * ratio,
                seed = p.seed xor (key * 7919), bodySeed = p.cabinetSeed,
                strikePosition = p.strikePosition + if (key % 2 == 1) .027f else -.019f,
                malletHardness = p.malletHardness * if (grace) .65f else if (key % 2 == 0) .94f else 1f,
                decayMs = if (i == start.lastIndex) p.decayMs else minOf(p.decayMs, 380f / p.decayFactor)
            ).validated()
            FloatRenderCapture.direct { hit(bar) }.also { strikes[key] = it }
        }
        length = maxOf(length, minOf(limit, start[i] + samples.size))
    }
    val mix = OfflineFloatAdmission.floats(length)
    for (i in start.indices) {
        if (start[i] >= length) break
        val key = if (tremolo) (if (i == start.lastIndex) 2 else i % 2) else i
        val samples = checkNotNull(strikes[key])
        val gain = when {
            tremolo -> (.76f - .035f * abs(i - 6)) * if (i % 2 == 0) 1f else .91f
            gliss -> .62f + .04f * i
            else -> if (i == 0) .36f else .88f
        }
        for (j in 0 until minOf(samples.size, length - start[i])) {
            if ((j and 1023) == 0) checked()
            mix[start[i] + j] += samples[j] * gain
        }
    }
    FloatRenderCapture.hintCapacity(length)
    for (i in mix.indices) {
        if ((i and 1023) == 0) checked()
        val x = mix[i].toDouble()
        val value = if (abs(x) <= .8) x else kotlin.math.sign(x) * (.8 + .2 * tanh((abs(x) - .8) * 5))
        FloatRenderCapture.record(value)
    }
    FloatRenderCapture.finishNative(length, exactLength = true, fadeEnd = false)
    return ShortArray(0)
}
