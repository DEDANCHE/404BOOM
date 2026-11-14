package com.dedanche.sp404companion.core.audio

internal object NativeAudio {
    init { System.loadLibrary("boom_audio") }
    external fun create(): Long
    external fun destroy(handle: Long)
    external fun service(handle: Long): Int
    external fun suspend(handle: Long, pause: Boolean)
    external fun device(handle: Long, deviceId: Int)
    external fun load(handle: Long, pcm: ShortArray): Long
    external fun retire(handle: Long, sampleId: Long)
    external fun play(handle: Long, sampleId: Long, group: Int, frame: Long, gain: Float): Boolean
    external fun command(handle: Long, kind: Int, token: Int): Boolean
    external fun note(handle: Long, values: FloatArray, note: Int, token: Int, velocity: Float, legato: Boolean, held: Boolean, frame: Long): Boolean
    external fun groove(handle: Long, ids: LongArray, groups: IntArray, masks: IntArray, bpm: Float, swing: Float, bass: FloatArray, notes: IntArray, legato: Boolean): Boolean
    external fun clock(handle: Long): Long
    external fun step(handle: Long): Int
    external fun peak(handle: Long): Float
    external fun metrics(handle: Long): LongArray
}

/** Explicit JNI field layout, shared with BassPatch in AudioCore.h. */
internal fun Sub808Patch.liveValues(): FloatArray {
    val p = validated()
    return floatArrayOf(
        p.attackMs, p.decayMs, p.sustainLevel, p.releaseMs, p.punchSemi, p.punchDecayMs,
        p.drive, p.toneHz, p.subOsc, p.secondHarmonic, p.thirdHarmonic, p.velocitySens,
        p.level, p.resonance, p.glideMs, p.driveCharacter.ordinal.toFloat(), p.clickType.ordinal.toFloat(),
        p.clickLevel, p.glideCurve.ordinal.toFloat(), p.vintageMode.ordinal.toFloat(), p.transientPunch,
        p.phaseStartDeg, p.lfoRate, p.lfoDepth, p.noiseGrit, p.detuneCents, p.sustainPunch,
        p.filterEnvSemi, p.subHarmonicShape, p.filterDecayMs, p.waveShapeMix,
        if (p.organDrawbars) 1f else 0f, p.glideFromNote?.toFloat() ?: -1f, p.tuneCents,
        if (p.subProtect) 1f else 0f, p.genre?.ordinal?.toFloat() ?: -1f,
        if (p.ladderFilter) 1f else 0f, p.accent, p.tempoBpm, 1f
    )
}

data class PreviewPerformance(
    val live808: Boolean = false,
    val legato: Boolean = false,
    val hold: Boolean = false,
    val bufferFrames: Int = 0,
    val underruns: Long = 0,
    val droppedCommands: Long = 0,
    val error: String? = null
)
