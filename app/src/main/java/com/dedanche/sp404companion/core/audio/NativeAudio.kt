package com.dedanche.sp404companion.core.audio

internal object NativeAudio {
    init { System.loadLibrary("boom_audio") }
    external fun create(): Long
    external fun destroy(handle: Long)
    external fun service(handle: Long): Int
    external fun suspend(handle: Long, pause: Boolean)
    external fun device(handle: Long, deviceId: Int)
    external fun load(handle: Long, pcm: ShortArray, hat: Int, stereo: Boolean): Long
    external fun loadMallet(
        handle: Long, pcm: ShortArray, attacks: ShortArray, attackFrames: Int,
        tubeHz: Float, tubeQ: Float, motorHz: Float, motorDepth: Float
    ): Long
    external fun loadFm(handle: Long, pcm: ShortArray, attacks: ShortArray?, attackFrames: Int, hat: Int): Long
    external fun malletPedal(handle: Long, open: Boolean): Boolean
    external fun retire(handle: Long, sampleId: Long)
    external fun play(handle: Long, sampleId: Long, group: Int, frame: Long, gain: Float): Boolean
    external fun command(handle: Long, kind: Int, token: Int): Boolean
    external fun stopGrooveForReload(handle: Long)
    external fun note(handle: Long, values: FloatArray, note: Int, token: Int, velocity: Float, legato: Boolean, held: Boolean, frame: Long): Boolean
    external fun macroFilter(handle: Long, mode: Int, cutoffHz: Float, resonanceQ: Float): Boolean
    external fun groove(handle: Long, requestId: Long, ids: LongArray, groups: IntArray, masks: IntArray, bpm: Float, swing: Float, bass: FloatArray, notes: IntArray, legato: Boolean, velocities: IntArray, delays: IntArray): Boolean
    external fun sequence(handle: Long, id: Long, slot: Int, bpm: Int, length: Int, beats: Int, ids: LongArray, groups: IntArray,
                          hits: IntArray, immediate: Boolean, countInBars: Int, countInVolume: Int,
                          oneShot: Boolean, afterId: Long): Boolean
    internal const val SEQUENCE_TICK_BITS = 18
    external fun renderSequenceOffline(handle: Long, frames: Int, output: java.nio.ByteBuffer, tracks: IntArray): Boolean
    external fun stopSequence(handle: Long)
    external fun cancelSequence(handle: Long, slot: Int, through: Long)
    external fun playSeqPad(handle: Long, id: Long, group: Int, track: Int, gain: Float): Boolean
    external fun sequenceMix(handle: Long, gains: FloatArray)
    external fun sequencePosition(handle: Long): Long
    external fun sequenceCapture(handle: Long, inputNs: Long, trace: LongArray? = null): Long
    external fun sequenceMetronome(handle: Long, level: Int)
    external fun clock(handle: Long): Long
    external fun presentationTime(handle: Long, frame: Long): Long
    external fun drainGrooveEvents(handle: Long, output: LongArray): Int
    external fun grooveEventDrops(handle: Long): Long
    external fun peak(handle: Long): Float
    external fun metrics(handle: Long): LongArray
}

/** Explicit texture mode codes shared with TextureMode in AudioCore.h. */
internal enum class LiveBassTexture(val code: Float) {
    NONE(0f),
    AMAPIANO_LOG(1f),
    DONK_BOUNCE(2f),
    TECHNO_RUMBLE(3f);

    companion object {
        fun fromGenre(genre: Sub808Genre?): LiveBassTexture = when (genre) {
            Sub808Genre.AMAPIANO_LOG -> AMAPIANO_LOG
            Sub808Genre.DONK_BOUNCE -> DONK_BOUNCE
            Sub808Genre.TECHNO_RUMBLE -> TECHNO_RUMBLE
            else -> NONE
        }
    }
}

/** Matches KitShaper's -13.5 dBFS active-RMS target for Sub808 pads so Live808 matches sampled pads. */
internal fun Sub808Patch.liveNormalizationGain(): Float {
    val sustain = sustainLevel.coerceIn(0f, 1f).toDouble()
    val envRms = kotlin.math.sqrt(
        sustain * sustain + 0.8026 * sustain * (1.0 - sustain) + 0.2224 * (1.0 - sustain) * (1.0 - sustain)
    ).coerceAtLeast(0.18)
    val d = drive.coerceIn(0f, 1f).toDouble()
    val waveFactor = (0.68 + 0.20 * d) * (1.0 - 0.12 * waveShapeMix.coerceIn(0f, 1f)) *
        (1.0 + 0.125 * accent.coerceIn(0f, 1f))
    val estimatedRawRms = (envRms * waveFactor).coerceAtLeast(0.15)
    val targetRms = 0.211349 // 10^(-13.5 / 20)
    return (targetRms / estimatedRawRms).toFloat().coerceIn(0.18f, 1.15f)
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
        if (p.subProtect) 1f else 0f, LiveBassTexture.fromGenre(p.genre).code,
        if (p.ladderFilter) 1f else 0f, p.accent, p.tempoBpm, p.liveNormalizationGain()
    )
}

data class PreviewPerformance(
    val live808: Boolean = false,
    val legato: Boolean = false,
    val hold: Boolean = false,
    val bufferFrames: Int = 0,
    val underruns: Long = 0,
    val droppedCommands: Long = 0,
    val error: String? = null,
    val malletPedalOpen: Boolean = true
)
