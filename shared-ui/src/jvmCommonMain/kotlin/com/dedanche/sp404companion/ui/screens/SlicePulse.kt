package com.dedanche.sp404companion.ui.screens

import com.dedanche.sp404companion.core.audio.*

internal data class SlicePulse(
    val bpm: Int?,
    val confidence: Int,
    val note: String?,
    val hz: Int? = null,
    val firstBeat: Int? = null,
    val keyRootMidi: Int? = null,
    val keyScale: MusicalScale? = null,
    val keyLabel: String? = null,
    val keyConfidence: Int = 0
)

/** Bounded analysis of the source via [SampleKeyBpmAnalyzer]. Never changes the marks or the playback rate. */
internal fun estimatePulse(
    audio: DecodedAudio,
    check: () -> Unit,
    from: Int = 0,
    untilFrame: Int = audio.totalFrames
): SlicePulse {
    val result = SampleKeyBpmAnalyzer.analyze(audio, from, untilFrame, check)
    return SlicePulse(
        bpm = result.bpm,
        confidence = result.bpmConfidence,
        note = result.f0Note,
        hz = result.f0Hz,
        firstBeat = result.firstBeat,
        keyRootMidi = result.keyRootMidi,
        keyScale = result.keyScale,
        keyLabel = result.keyLabel,
        keyConfidence = result.keyConfidence
    )
}
