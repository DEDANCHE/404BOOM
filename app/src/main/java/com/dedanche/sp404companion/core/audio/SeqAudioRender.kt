package com.dedanche.sp404companion.core.audio

import com.dedanche.sp404companion.core.seq.SEQ_TICKS_PER_BEAT
import com.dedanche.sp404companion.core.seq.SEQ_TRACKS
import com.dedanche.sp404companion.core.seq.SeqAddress
import com.dedanche.sp404companion.core.seq.SeqPattern
import com.dedanche.sp404companion.core.seq.SeqTimedEvent
import com.dedanche.sp404companion.core.usb.Sp404UsbProtocol
import com.dedanche.sp404companion.core.usb.WavBitFormat
import java.io.DataInputStream
import java.io.File
import java.io.InputStream
import java.io.FilterOutputStream
import java.io.OutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.file.Files
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlin.math.roundToInt

internal fun KitPad.sequenceStereoPcm(): ShortArray? = stereoPcm?.takeIf { it.isNotEmpty() && it.size % 2 == 0 }

internal fun List<SeqTimedEvent>.nativeSequenceWords(): IntArray {
    val words = IntArray(size * 5)
    forEachIndexed { index, (event, start, end) ->
        val at = index * 5
        words[at] = start
        words[at + 1] = event.sound.index
        words[at + 2] = event.velocity
        words[at + 3] = if (event.gate) end - start else 0
        words[at + 4] = event.pitch
    }
    return words
}

/** Renders through an isolated instance of the native sequencer, without an output stream. */
internal object SeqAudioRender {
    private const val CHANNELS = 2
    private const val CHUNK_FRAMES = 1024
    private val unsafeName = Regex("[^A-Za-z0-9_-]+")

    enum class Phase { RENDER, ZIP }

    private class ProgressCounter(private val total: Long, private val report: (Int) -> Unit) {
        private var completed = 0L
        private var reported = 0

        fun advance(count: Int) {
            completed += count
            val percent = (completed * 100 / total).toInt()
            if (percent > reported) {
                reported = percent
                report(percent)
            }
        }
    }

    suspend fun write(
        output: OutputStream,
        cacheDir: File,
        pattern: SeqPattern,
        sounds: Map<SeqAddress, KitPad>,
        gains: FloatArray,
        multipad: Boolean,
        onProgress: (Phase, Int) -> Unit
    ) {
        val hits = pattern.loopTimeline().filter { it.event.sound in sounds }
        require(hits.isNotEmpty()) { "NO PLAYABLE NOTES IN THE LOOP" }
        val rate = DrumSynth.SAMPLE_RATE
        val frames = pattern.renderFrames(rate).roundToInt()
        val tracks = if (multipad) hits.map { it.event.sound }.distinct().sortedBy { it.index } else emptyList()
        val handle = NativeAudio.create()
        check(handle != 0L) { "AUDIO RENDER UNAVAILABLE" }
        try {
            val ids = LongArray(SEQ_TRACKS)
            val groups = IntArray(SEQ_TRACKS)
            for ((address, pad) in sounds) {
                currentCoroutineContext().ensureActive()
                ids[address.index] = loadSound(handle, pad)
                groups[address.index] = pad.muteGroup
            }
            NativeAudio.sequenceMix(handle, gains)
            schedule(handle, 1L, SEQ_TRACKS, pattern, ids, groups, hits, afterId = 0L)
            if (multipad) {
                writeStems(handle, tracks, sounds, frames, rate, cacheDir, output, onProgress)
            } else {
                val progress = ProgressCounter(frames.toLong()) { onProgress(Phase.RENDER, it) }
                output.write(Sp404UsbProtocol.wavHeader(frames * CHANNELS, WavBitFormat.PCM_16BIT, rate, CHANNELS))
                render(handle, frames, IntArray(0), listOf(output), pcm16 = true, fadeOutFrames = minOf(rate / 200, frames / 4), onFramesRendered = progress::advance)
            }
        } finally {
            NativeAudio.destroy(handle)
        }
    }

    data class ChainWavPlan(val endpoints: List<Int>, val header: ByteArray) {
        val durationMillis: Long get() = endpoints.last() * 1000L / DrumSynth.SAMPLE_RATE
        val bytes: Long get() = header.size + endpoints.last().toLong() * CHANNELS * Short.SIZE_BYTES
    }

    fun planChainWav(patterns: List<SeqPattern>): ChainWavPlan {
        require(patterns.isNotEmpty()) { "CHAIN IS EMPTY" }
        val rate = DrumSynth.SAMPLE_RATE
        var boundary = 0.0
        val endpoints = patterns.map { pattern ->
            boundary += pattern.renderFrames(rate)
            boundary.roundToInt()
        }
        val header = Sp404UsbProtocol.wavHeader(endpoints.last() * CHANNELS, WavBitFormat.PCM_16BIT, rate, CHANNELS)
        return ChainWavPlan(endpoints, header)
    }

    suspend fun writeChain(
        output: OutputStream,
        entries: List<Pair<SeqAddress, SeqPattern>>,
        sounds: Map<SeqAddress, KitPad>,
        gains: FloatArray,
        plan: ChainWavPlan,
        onProgress: (Phase, Int) -> Unit
    ) {
        val hits = entries.map { (_, pattern) -> pattern.loopTimeline().filter { it.event.sound in sounds } }
        require(hits.any { it.isNotEmpty() }) { "NO PLAYABLE NOTES IN THE CHAIN" }
        val needed = hits.map { notes -> notes.mapTo(mutableSetOf()) { it.event.sound } }

        val handle = NativeAudio.create()
        check(handle != 0L) { "AUDIO RENDER UNAVAILABLE" }
        try {
            NativeAudio.sequenceMix(handle, gains)
            val loaded = mutableMapOf<SeqAddress, Long>()
            suspend fun scheduleEntry(index: Int) {
                val current = needed[index]
                val previous = needed.getOrNull(index - 1).orEmpty()
                val iterator = loaded.iterator()
                while (iterator.hasNext()) {
                    val (sound, id) = iterator.next()
                    if (sound !in current && sound !in previous) {
                        NativeAudio.retire(handle, id)
                        iterator.remove()
                    }
                }
                val ids = LongArray(SEQ_TRACKS)
                val groups = IntArray(SEQ_TRACKS)
                for (sound in current) {
                    currentCoroutineContext().ensureActive()
                    val pad = sounds.getValue(sound)
                    ids[sound.index] = loaded.getOrPut(sound) { loadSound(handle, pad) }
                    groups[sound.index] = pad.muteGroup
                }
                val (slot, pattern) = entries[index]
                schedule(handle, index.toLong() + 1, slot.index, pattern, ids, groups, hits[index], index.toLong())
            }

            val noStems = IntArray(0)
            val outputs = listOf(output)
            val progress = ProgressCounter(plan.endpoints.last().toLong()) { onProgress(Phase.RENDER, it) }
            output.write(plan.header)
            scheduleEntry(0)
            for (index in entries.indices) {
                val frames = plan.endpoints[index] - (plan.endpoints.getOrNull(index - 1) ?: 0)
                // Let the audio clock activate this entry at its first frame before queueing its successor.
                render(handle, 1, noStems, outputs, pcm16 = true, onFramesRendered = progress::advance)
                val request = NativeAudio.sequencePosition(handle) ushr NativeAudio.SEQUENCE_TICK_BITS
                check(request == index.toLong() + 1) { "CHAIN TRANSITION FAILED · ${entries[index].first.label}" }
                if (index < entries.lastIndex) scheduleEntry(index + 1)
                val fadeOutFrames = if (index == entries.lastIndex) {
                    minOf(DrumSynth.SAMPLE_RATE / 200, (frames - 1) / 4)
                } else 0
                render(handle, frames - 1, noStems, outputs, pcm16 = true, fadeOutFrames = fadeOutFrames, onFramesRendered = progress::advance)
            }
        } finally {
            NativeAudio.destroy(handle)
        }
    }

    suspend fun readBouncePad(input: InputStream, bytes: Long, name: String, availablePcmBytes: Long): KitPad {
        val rate = DrumSynth.SAMPLE_RATE
        val format = WavBitFormat.PCM_16BIT
        val headerLength = Sp404UsbProtocol.wavHeader(0, format, rate, CHANNELS).size
        val frameBytes = CHANNELS * Short.SIZE_BYTES
        val dataBytes = bytes - headerLength
        require(dataBytes > 0 && dataBytes % frameBytes == 0L) { "INVALID BOUNCE WAV" }
        val frames = dataBytes / frameBytes
        require(frames <= availablePcmBytes / ((CHANNELS + 1) * Short.SIZE_BYTES)) {
            "BOUNCE EXCEEDS AVAILABLE [PADS] AUDIO MEMORY"
        }
        val frameCount = frames.toInt()
        val expectedHeader = Sp404UsbProtocol.wavHeader(frameCount * CHANNELS, format, rate, CHANNELS)
        val stream = DataInputStream(input)
        val header = ByteArray(headerLength)
        stream.readFully(header)
        require(header.contentEquals(expectedHeader)) { "INVALID BOUNCE WAV" }

        val stereo = ShortArray(frameCount * CHANNELS)
        val mono = ShortArray(frameCount)
        val buffer = ByteBuffer.allocate(64 * 1024).order(ByteOrder.LITTLE_ENDIAN)
        var frame = 0
        while (frame < frameCount) {
            currentCoroutineContext().ensureActive()
            val count = minOf(frameCount - frame, buffer.capacity() / frameBytes)
            stream.readFully(buffer.array(), 0, count * frameBytes)
            buffer.clear()
            repeat(count) {
                val left = buffer.short
                val right = buffer.short
                stereo[frame * CHANNELS] = left
                stereo[frame * CHANNELS + 1] = right
                mono[frame] = ((left.toInt() + right.toInt()) / 2).toShort()
                frame++
            }
        }
        return KitPad(0, name, mono, stereoPcm = stereo, preserveRenderedAudio = true)
    }

    private fun SeqPattern.renderFrames(rate: Int): Double =
        loopLengthTicks * (rate * 60.0 / (bpm * SEQ_TICKS_PER_BEAT))

    private fun loadSound(handle: Long, pad: KitPad): Long {
        val stereo = pad.sequenceStereoPcm()
        val id = NativeAudio.load(handle, stereo ?: pad.pcm, pad.hatPriority(), stereo != null)
        require(id != 0L) { "PATTERN EXCEEDS AUDIO SAMPLE BUDGET" }
        return id
    }

    private fun schedule(
        handle: Long, id: Long, slot: Int, pattern: SeqPattern, ids: LongArray, groups: IntArray,
        hits: List<SeqTimedEvent>, afterId: Long
    ) {
        check(NativeAudio.sequence(handle, id, slot, pattern.bpm, pattern.loopLengthTicks, pattern.beats,
            ids, groups, hits.nativeSequenceWords(), afterId == 0L, 0, 0, true, afterId)) {
            "PATTERN AUDIO COULD NOT BE SCHEDULED"
        }
    }

    private suspend fun writeStems(
        handle: Long, tracks: List<SeqAddress>, sounds: Map<SeqAddress, KitPad>, frames: Int, rate: Int,
        cacheDir: File, output: OutputStream, onProgress: (Phase, Int) -> Unit
    ) {
        val header = Sp404UsbProtocol.wavHeader(frames * CHANNELS, WavBitFormat.FLOAT_32BIT, rate, CHANNELS)
        val rawBytes = frames.toLong() * tracks.size * CHANNELS * Float.SIZE_BYTES
        val requiredBytes = rawBytes + header.size.toLong() * tracks.size
        require(cacheDir.usableSpace >= requiredBytes) { "NOT ENOUGH STORAGE FOR MULTIPAD EXPORT" }
        val directory = Files.createTempDirectory(cacheDir.toPath(), "seq-stems-").toFile()
        try {
            val files = tracks.map { address ->
                val padName = unsafeName.replace(sounds.getValue(address).name, "_").trim('_').take(64)
                File(directory, if (padName.isEmpty()) "${address.label}.wav" else "${address.label}_$padName.wav")
            }
            val renderProgress = ProgressCounter(frames.toLong()) { onProgress(Phase.RENDER, it) }
            val writers = ArrayList<OutputStream>(files.size)
            try {
                for (file in files) {
                    currentCoroutineContext().ensureActive()
                    val stream = file.outputStream().buffered(32 * 1024)
                    writers += stream
                    stream.write(header)
                }
                render(handle, frames, tracks.map { it.index }.toIntArray(), writers, pcm16 = false,
                    onFramesRendered = renderProgress::advance)
                for (stream in writers) stream.flush()
            } finally {
                for (stream in writers) runCatching { stream.close() }
            }
            val nonClosingOutput = object : FilterOutputStream(output) {
                override fun write(bytes: ByteArray, offset: Int, size: Int) = out.write(bytes, offset, size)
                override fun close() = flush()
            }
            onProgress(Phase.ZIP, 0)
            val zipProgress = ProgressCounter(requiredBytes) { onProgress(Phase.ZIP, it) }
            ZipOutputStream(nonClosingOutput).use { archive ->
                val buffer = ByteArray(64 * 1024)
                for (file in files) {
                    archive.putNextEntry(ZipEntry(file.name))
                    file.inputStream().use { input ->
                        while (true) {
                            currentCoroutineContext().ensureActive()
                            val count = input.read(buffer)
                            if (count < 0) break
                            archive.write(buffer, 0, count)
                            zipProgress.advance(count)
                        }
                    }
                    archive.closeEntry()
                    file.delete()
                }
            }
        } finally {
            directory.deleteRecursively()
        }
    }

    private suspend fun render(
        handle: Long, frames: Int, tracks: IntArray, outputs: List<OutputStream>, pcm16: Boolean,
        fadeOutFrames: Int = 0,
        onFramesRendered: (Int) -> Unit
    ) {
        val native = ByteBuffer.allocateDirect(CHUNK_FRAMES * CHANNELS * Float.SIZE_BYTES * (tracks.size + 1))
            .order(ByteOrder.nativeOrder())
        val samples = native.asFloatBuffer()
        val wav = ByteBuffer.allocate(CHUNK_FRAMES * CHANNELS * Float.SIZE_BYTES).order(ByteOrder.LITTLE_ENDIAN)
        var renderedSoFar = 0
        var remaining = frames
        while (remaining > 0) {
            currentCoroutineContext().ensureActive()
            val count = minOf(remaining, CHUNK_FRAMES)
            val sampleCount = count * CHANNELS
            check(NativeAudio.renderSequenceOffline(handle, count, native, tracks)) { "PATTERN AUDIO RENDER FAILED" }
            for ((index, output) in outputs.withIndex()) {
                val offset = if (pcm16) 0 else (index + 1) * sampleCount
                wav.clear()
                for (sample in offset until offset + sampleCount) {
                    val frameIndex = renderedSoFar + (sample - offset) / CHANNELS
                    val fade = if (pcm16 && fadeOutFrames > 0 && frameIndex >= frames - fadeOutFrames) {
                        ((frames - 1 - frameIndex).coerceAtLeast(0).toFloat() / fadeOutFrames)
                    } else 1f
                    val value = samples.get(sample) * fade
                    if (pcm16) wav.putShort((value.coerceIn(-1f, 1f) * 32767f).roundToInt().toShort())
                    else wav.putFloat(value)
                }
                output.write(wav.array(), 0, wav.position())
            }
            renderedSoFar += count
            remaining -= count
            onFramesRendered(count)
        }
    }
}
