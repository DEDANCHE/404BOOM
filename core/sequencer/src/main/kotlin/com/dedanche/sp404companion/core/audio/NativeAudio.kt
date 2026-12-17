package com.dedanche.sp404companion.core.audio

import java.io.File
import java.nio.file.Files

object NativeAudio {
    val isAvailable: Boolean = loadNativeLibrary()

    private fun loadNativeLibrary(): Boolean {
        try {
            System.loadLibrary("boom_audio")
            return true
        } catch (_: UnsatisfiedLinkError) {
            return loadBundledDesktopLibrary()
        }
    }

    private fun loadBundledDesktopLibrary(): Boolean {
        val osName = System.getProperty("os.name").orEmpty().lowercase()
        val osArch = System.getProperty("os.arch").orEmpty().lowercase()
        val archTag = when {
            osArch.contains("aarch64") || osArch.contains("arm64") -> "arm64"
            else -> "x64"
        }
        val (osTag, libFileName) = when {
            osName.contains("win") -> "windows" to "boom_audio.dll"
            osName.contains("mac") || osName.contains("darwin") -> "macos" to "libboom_audio.dylib"
            else -> "linux" to "libboom_audio.so"
        }
        val resourcePath = "/native/$osTag-$archTag/$libFileName"
        val stream = NativeAudio::class.java.getResourceAsStream(resourcePath) ?: return false
        return runCatching {
            val tempDir = Files.createTempDirectory("404boom_native_").toFile().apply { deleteOnExit() }
            val outFile = File(tempDir, libFileName).apply { deleteOnExit() }
            stream.use { input ->
                outFile.outputStream().use { output -> input.copyTo(output) }
            }
            System.load(outFile.absolutePath)
            true
        }.getOrDefault(false)
    }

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

data class PreviewPerformance(
    val bufferFrames: Int = 0,
    val underruns: Long = 0,
    val droppedCommands: Long = 0,
    val engineMode: String = "UNKNOWN",
    val error: String? = null,
    val malletPedalOpen: Boolean = true
)
