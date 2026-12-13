package com.dedanche.sp404companion.core.audio

import kotlin.math.abs
import kotlin.math.log2
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** Choose a musical note in the instrument's register, never clamp a note to arbitrary Hz. */
internal fun percussionScaleHz(midi: Int, root: Int, scale: MusicalScale, minHz: Float, maxHz: Float): Float {
    require(minHz.isFinite() && maxHz.isFinite() && minHz > 0 && maxHz >= minHz)
    val candidates = (12..108).filter { note ->
        val hz = Sub808Synth.midiToHz(note).toFloat()
        hz in minHz..maxHz && Math.floorMod(note - root, 12) in scale.intervals
    }
    if (candidates.isNotEmpty()) {
        val note = candidates.minWith(compareBy<Int>(
            { if (Math.floorMod(it - midi, 12) == 0) 0 else 1 },
            { abs(it - midi) }, { it }
        ))
        return Sub808Synth.midiToHz(note).toFloat()
    }
    // Sparse scales (e.g. Hirajoshi) can have a 4-semitone gap spanning a tight drum register;
    // pick the nearest in-scale note to the register center instead of crashing.
    val scaleNotes = (12..108).filter { note -> Math.floorMod(note - root, 12) in scale.intervals }
    require(scaleNotes.isNotEmpty()) { "Selected scale contains no playable notes" }
    val centerHz = sqrt(minHz.toDouble() * maxHz.toDouble())
    val centerMidi = 69.0 + 12.0 * log2(centerHz / 440.0)
    val note = scaleNotes.minWith(compareBy<Int>(
        { abs(it - centerMidi) },
        { abs(it - midi) },
        { it }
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

internal fun reservePercussionHeadroomFloat(
    pcm: FloatArray,
    ceilingDb: Double = -1.5,
    inPlace: Boolean = false
): FloatArray {
    require(ceilingDb.isFinite() && ceilingDb <= 0.0)
    val ceiling = 10.0.pow(ceilingDb / 20.0)
    var peak = 0.0
    var hasNonFinite = false
    for (s in pcm) {
        if (!s.isFinite()) {
            hasNonFinite = true
            continue
        }
        val a = abs(s.toDouble())
        if (a > peak) peak = a
    }
    if (peak <= ceiling) {
        if (!hasNonFinite) return pcm
        val out = if (inPlace) pcm else FloatArray(pcm.size)
        for (i in pcm.indices) out[i] = if (pcm[i].isFinite()) pcm[i] else 0f
        return out
    }
    val gain = ceiling / peak
    val out = if (inPlace) pcm else FloatArray(pcm.size)
    for (i in pcm.indices) {
        val s = pcm[i]
        out[i] = if (s.isFinite()) (s * gain).toFloat() else 0f
    }
    return out
}
