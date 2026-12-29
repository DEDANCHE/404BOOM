package com.dedanche.sp404companion.core.audio

object NativeAudio {
    // Direct JNI calls such as create() must also initialize the shared loader.
    val isAvailable: Boolean = NativeBoomLibrary.isAvailable

    external fun create(): Long
    external fun destroy(handle: Long)
    external fun service(handle: Long): Int
    external fun suspend(handle: Long, pause: Boolean)
    external fun device(handle: Long, deviceId: Int)
    external fun outputDevices(): Array<String>
    external fun load(handle: Long, pcm: ShortArray, hat: Int, stereo: Boolean, expressive: Boolean = false, strike: Int = 0): Long
    external fun damp(handle: Long, sampleId: Long, ms: Int): Boolean
    external fun loadMallet(
        handle: Long, pcm: ShortArray, attacks: ShortArray?, attackFrames: Int,
        tubeHz: Float, tubeQ: Float, motorHz: Float, motorDepth: Float, expressive: Boolean, stagePosition: Float, stageWidth: Float
    ): Long
    external fun loadFm(handle: Long, pcm: ShortArray, attacks: ShortArray?, attackFrames: Int, hat: Int, expressive: Boolean = false, strike: Int = 0): Long
    external fun malletPedal(handle: Long, open: Boolean): Boolean
    external fun retire(handle: Long, sampleId: Long)
    external fun play(handle: Long, sampleId: Long, group: Int, frame: Long, gain: Float): Boolean
    external fun command(handle: Long, kind: Int): Boolean
    external fun stopGrooveForReload(handle: Long)
    external fun macroFilter(handle: Long, mode: Int, cutoffHz: Float, resonanceQ: Float): Boolean
    external fun groove(handle: Long, requestId: Long, ids: LongArray, groups: IntArray, masks: IntArray, bpm: Float, swing: Float, velocities: IntArray, delays: IntArray): Boolean
    external fun sequence(handle: Long, id: Long, slot: Int, bpm: Int, length: Int, beats: Int, ids: LongArray, groups: IntArray,
                          hits: IntArray, immediate: Boolean, countInBars: Int, countInVolume: Int,
                          oneShot: Boolean, afterId: Long): Boolean
    const val SEQUENCE_TICK_BITS = 18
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

/** A stored recording and a hardware emulation must replay their exact PCM. */
internal fun KitPad.expressiveStrikes(): Boolean =
    renderRecipe?.profile?.expressive == true && !preserveRenderedAudio && KitShaper.hasPatch(this) &&
        chipPatch == null && vintageDrumPatch == null && sub808Patch == null && drumPatch?.rhythmModel == null

internal fun KitPad.strikeFamily(): Int = if (!expressiveStrikes()) 0 else when (voice) {
    DrumVoice.KICK -> 1
    DrumVoice.SNARE -> 2
    DrumVoice.TOM -> 3
    DrumVoice.OPEN_HAT, DrumVoice.CLOSED_HAT -> 4
    DrumVoice.CYMBAL -> 5
    else -> 0
}

data class PreviewPerformance(
    val bufferFrames: Int = 0,
    val underruns: Long = 0,
    val droppedCommands: Long = 0,
    val engineMode: String = "UNKNOWN",
    val error: String? = null,
    val malletPedalOpen: Boolean = true
)
