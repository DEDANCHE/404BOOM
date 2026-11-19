package com.dedanche.sp404companion.core.audio

import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.roundToInt

/** Choose a musical note in the instrument's register, never clamp a note to arbitrary Hz. */
internal fun percussionScaleHz(midi: Int, root: Int, scale: MusicalScale, minHz: Float, maxHz: Float): Float {
    require(minHz.isFinite() && maxHz.isFinite() && minHz > 0 && maxHz >= minHz)
    val candidates = (12..108).filter { note ->
        val hz = Sub808Synth.midiToHz(note).toFloat()
        hz in minHz..maxHz && Math.floorMod(note - root, 12) in scale.intervals
    }
    require(candidates.isNotEmpty()) { "Instrument register contains no notes in selected scale" }
    val note = candidates.minWith(compareBy<Int>(
        { if (Math.floorMod(it - midi, 12) == 0) 0 else 1 },
        { abs(it - midi) }, { it }
    ))
    return Sub808Synth.midiToHz(note).toFloat()
}

internal fun KitPad.isWorldPercussion(): Boolean =
    percPatch != null || africanPercPatch != null || asianPercPatch != null || membranePatch != null

/** Transparent whole-buffer attenuation; no compression, makeup gain, or extra coloration. */
internal fun reservePercussionHeadroom(pcm: ShortArray, ceilingDb: Double = -1.5): ShortArray {
    require(ceilingDb.isFinite() && ceilingDb <= 0.0)
    val ceiling = (32767 * 10.0.pow(ceilingDb / 20.0)).roundToInt()
    val peak = pcm.maxOfOrNull { abs(it.toInt()) } ?: return pcm
    if (peak <= ceiling) return pcm
    val gain = ceiling.toDouble() / peak
    return ShortArray(pcm.size) { (pcm[it] * gain).roundToInt().toShort() }
}

internal fun reservePercussionHeadroomFloat(pcm: FloatArray, ceilingDb: Double = -1.5): FloatArray {
    require(ceilingDb.isFinite() && ceilingDb <= 0.0)
    val ceiling = 10.0.pow(ceilingDb / 20.0)
    var peak = 0.0
    for (s in pcm) {
        val a = abs(s.toDouble())
        if (a > peak) peak = a
    }
    if (peak <= ceiling) return pcm
    val gain = ceiling / peak
    return FloatArray(pcm.size) { (pcm[it] * gain).toFloat() }
}
