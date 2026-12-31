package com.dedanche.sp404companion.desktop

import com.dedanche.sp404companion.core.audio.AudioPlatformBridge
import com.dedanche.sp404companion.core.audio.DecodedAudio
import com.dedanche.sp404companion.core.audio.KitPad
import com.dedanche.sp404companion.core.audio.KitShapingConfig
import com.dedanche.sp404companion.core.audio.NativeAudio
import com.dedanche.sp404companion.core.audio.PcmResampler
import com.dedanche.sp404companion.core.audio.PreviewAudioRouting
import com.dedanche.sp404companion.core.audio.WavFileDecoder
import com.dedanche.sp404companion.core.audio.generateWaveformPeaks
import com.dedanche.sp404companion.core.storage.AudioDecoderBackend
import com.dedanche.sp404companion.core.storage.BatchBankEntry
import com.dedanche.sp404companion.core.storage.JvmAtomicFile
import com.dedanche.sp404companion.core.storage.KeyValueStore
import com.dedanche.sp404companion.core.storage.PcmStorageIo
import com.dedanche.sp404companion.core.storage.PlatformDocumentSink
import com.dedanche.sp404companion.core.storage.PlatformDocumentSource
import com.dedanche.sp404companion.core.storage.PlatformFolderDestination
import com.dedanche.sp404companion.core.storage.PlatformFolderSource
import com.dedanche.sp404companion.core.storage.PlatformPaths
import com.dedanche.sp404companion.core.storage.PlatformZipDestination
import com.dedanche.sp404companion.core.storage.PulledSmpBank
import com.dedanche.sp404companion.core.storage.Sp404MidiBackend
import com.dedanche.sp404companion.core.storage.Sp404UsbBackend
import com.dedanche.sp404companion.core.storage.UsbPowerBackend
import com.dedanche.sp404companion.core.usb.BusFxRoutingMode
import com.dedanche.sp404companion.core.usb.Sp404FxBus
import com.dedanche.sp404companion.core.usb.Sp404LocalZipBuilder
import com.dedanche.sp404companion.core.usb.Sp404UsbProtocol
import com.dedanche.sp404companion.core.usb.UsbExportTarget
import com.dedanche.sp404companion.core.usb.UsbSamplerDevice
import com.dedanche.sp404companion.core.usb.WavBitFormat
import com.dedanche.sp404companion.core.trxs.KitData
import com.dedanche.sp404companion.core.trxs.MachineType
import com.dedanche.sp404companion.core.trxs.TrXsAudioBackend
import com.dedanche.sp404companion.core.trxs.TrXsMidiBackend
import com.dedanche.sp404companion.core.trxs.TrXsMidiDevice
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.File
import java.util.Properties
import java.util.Locale
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.ScheduledThreadPoolExecutor
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import javax.sound.midi.MidiDevice
import javax.sound.midi.MidiMessage
import javax.sound.midi.MidiSystem
import javax.sound.midi.Receiver
import javax.sound.midi.ShortMessage
import javax.sound.sampled.AudioFormat
import javax.sound.sampled.AudioSystem
import javax.sound.sampled.DataLine
import javax.sound.sampled.SourceDataLine
import javax.sound.sampled.UnsupportedAudioFileException
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.tanh


class JvmAudioDecoder : AudioDecoderBackend {
    override suspend fun decode(source: PlatformDocumentSource): Result<DecodedAudio> = withContext(Dispatchers.IO) {
        runCatching {
            val limit = 48 * 1024 * 1024
            require((source.sizeBytes ?: 0L) <= limit) { "Audio source exceeds 48 MiB" }
            val stream = source.openInputStream()
                ?: error("Cannot open audio source: ${source.displayName}")
            val bytes = stream.use { PcmStorageIo.readBoundedBytes(it, limit) }
                ?: error("Audio source exceeds 48 MiB")
            WavFileDecoder.decodeOrNull(bytes) { }?.let { return@runCatching it }

            try {
                AudioSystem.getAudioInputStream(ByteArrayInputStream(bytes)).use { ais ->
                    val baseFormat = ais.format
                    require(baseFormat.channels in 1..2) { "Only mono and stereo imports are supported" }
                    require(baseFormat.sampleRate in 8000f..192000f) { "Unsupported sample rate" }
                    val targetFormat = AudioFormat(
                        AudioFormat.Encoding.PCM_SIGNED,
                        baseFormat.sampleRate,
                        16,
                        baseFormat.channels,
                        baseFormat.channels * 2,
                        baseFormat.sampleRate,
                        false
                    )
                    AudioSystem.getAudioInputStream(targetFormat, ais).use { pcmStream ->
                        val rawBytes = PcmStorageIo.readBoundedBytes(pcmStream, limit)
                            ?: error("Decoded audio exceeds 48 MiB")
                        require(rawBytes.isNotEmpty()) { "Decoded audio stream is empty" }
                        val channels = targetFormat.channels.coerceAtLeast(1)
                        val totalShorts = rawBytes.size / 2
                        val frames = totalShorts / channels
                        require(frames > 0 && rawBytes.size % (channels * 2) == 0) { "Incomplete audio frame" }
                        require(frames.toLong() * 48000 / targetFormat.sampleRate.roundToInt() * channels * 2 <= limit) {
                            "Resampled audio exceeds 48 MiB"
                        }
                        val pcm = ShortArray(totalShorts)
                        ByteBuffer.wrap(rawBytes).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(pcm)
                        val sr = targetFormat.sampleRate.roundToInt().coerceIn(8000, 192000)
                        val resampled = PcmResampler.resample(pcm, channels, sr, 48000)
                        val outputFrames = resampled.size / channels
                        DecodedAudio(
                            pcmData = resampled,
                            channels = channels,
                            sampleRate = 48000,
                            totalFrames = outputFrames,
                            durationMs = outputFrames / 48L,
                            peaks = generateWaveformPeaks(resampled, channels, 4096)
                        )
                    }
                }
            } catch (_: UnsupportedAudioFileException) {
                decodeWithFfmpeg(bytes, source.displayName)
            }
        }
    }

    private fun decodeWithFfmpeg(bytes: ByteArray, displayName: String): DecodedAudio {
        val rawExt = displayName.substringAfterLast('.', "")
            .lowercase()
            .filter { it in 'a'..'z' || it in '0'..'9' }
        val ext = rawExt.takeIf { it.isNotEmpty() && it.length <= 8 }?.let { ".$it" } ?: ".bin"
        val tempFile = Files.createTempFile("404boom_dec_", ext).toFile()
        try {
            tempFile.writeBytes(bytes)
            val process = try {
                ProcessBuilder(
                    "ffmpeg", "-nostdin", "-v", "error", "-i", tempFile.absolutePath,
                    "-map", "0:a:0", "-f", "s16le", "-acodec", "pcm_s16le", "-ac", "2", "-ar", "48000", "pipe:1"
                ).redirectError(ProcessBuilder.Redirect.DISCARD).start()
            } catch (e: Exception) {
                error("Unsupported audio format '$displayName' (install ffmpeg for MP3/FLAC/OGG): ${e.message}")
            }
            val rawBytes = try {
                val readFuture = java.util.concurrent.CompletableFuture.supplyAsync {
                    process.inputStream.use { PcmStorageIo.readBoundedBytes(it, 32 * 1024 * 1024) }
                }
                val pcm = try {
                    readFuture.get(30L, java.util.concurrent.TimeUnit.SECONDS)
                        ?: error("Decoded audio exceeds 32 MB limit for '$displayName'")
                } catch (_: java.util.concurrent.TimeoutException) {
                    if (process.isAlive) process.destroyForcibly()
                    readFuture.cancel(true)
                    error("Audio decode timed out for '$displayName'")
                }
                val finished = process.waitFor(5L, java.util.concurrent.TimeUnit.SECONDS)
                check(finished) { "Audio decode timed out for '$displayName'" }
                val exitCode = process.exitValue()
                check(exitCode == 0 && pcm.size >= 4 && pcm.size % 4 == 0) { "Audio decode failed for '$displayName' (ffmpeg exit $exitCode)" }
                pcm
            } finally {
                if (process.isAlive) process.destroyForcibly()
            }
            val frames = rawBytes.size / 4
            val pcm = ShortArray(frames * 2)
            ByteBuffer.wrap(rawBytes).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(pcm)
            return DecodedAudio(
                pcmData = pcm,
                channels = 2,
                sampleRate = 48000,
                totalFrames = frames,
                durationMs = frames / 48L,
                peaks = generateWaveformPeaks(pcm, 2, 4096)
            )
        } finally {
            tempFile.delete()
        }
    }
}

// Convert only the next block so a retrigger can interrupt a long preview promptly.
internal fun streamPreviewPcm(
    samples: ShortArray, channels: Int, outputChannels: Int, gain: Float,
    isCurrent: () -> Boolean, write: (ByteArray, Int, Int) -> Int
) {
    require(channels in 1..2 && outputChannels in channels..2)
    val frameBytes = outputChannels * 2
    val block = ByteArray(4096)
    val end = samples.size - samples.size % channels
    var index = 0
    while (index < end && isCurrent()) {
        var size = 0
        while (index < end && size < block.size) {
            val value = (samples[index++] * gain).roundToInt().coerceIn(-32768, 32767)
            repeat(outputChannels / channels) {
                block[size++] = value.toByte()
                block[size++] = (value shr 8).toByte()
            }
        }
        var offset = 0
        while (offset < size && isCurrent()) {
            val written = write(block, offset, size - offset)
            if (written == 0) return
            check(written in 1..(size - offset) && written % frameBytes == 0)
            offset += written
        }
    }
}

class JvmTrXsAudioBackend : TrXsAudioBackend {
    private val executor = Executors.newSingleThreadExecutor { r ->
        Thread(r, "404BOOM-DesktopAudio").apply { isDaemon = true }
    }
    private val playGen = AtomicInteger(0)
    @Volatile
    private var activeLine: SourceDataLine? = null
    @Volatile
    private var released = false
    @Volatile
    private var preferredMixerName: String? = null

    fun setPreferredMixerName(name: String?) {
        preferredMixerName = name?.takeIf { it.isNotBlank() }
    }

    private var streamingDone: CompletableDeferred<Unit>? = null

    suspend fun playAndWait(audio: ShortArray, sampleRate: Int, channels: Int, gain: Float) {
        val done = CompletableDeferred<Unit>()
        if (!startPlayback(audio, sampleRate, channels, gain, done)) return
        try {
            done.await()
        } finally {
            // Cancellation of an old cue must never stop its replacement.
            synchronized(this) {
                if (streamingDone === done) {
                    if (!done.isCompleted) stop()
                    streamingDone = null
                }
            }
        }
    }

    override fun play(audio: ShortArray, sampleRate: Int, channels: Int, gain: Float) {
        startPlayback(audio, sampleRate, channels, gain, null)
    }

    @Synchronized
    private fun startPlayback(audio: ShortArray, sampleRate: Int, channels: Int, gain: Float,
                              done: CompletableDeferred<Unit>?): Boolean {
        if (audio.isEmpty() || released || !gain.isFinite()) return false
        val safeSr = sampleRate.coerceIn(8000, 96000)
        val safeCh = channels.coerceIn(1, 2)
        val safeGain = gain.coerceIn(0f, 1.5f)
        val snapshot = audio.clone()
        val gen = playGen.incrementAndGet()
        stopActiveLine()
        streamingDone = done
        executor.execute {
            if (released || playGen.get() != gen) return@execute
            runCatching {
                val targetMixerName = preferredMixerName
                fun openLineFor(format: AudioFormat): SourceDataLine {
                    val info = DataLine.Info(SourceDataLine::class.java, format)
                    fun open(line: SourceDataLine): SourceDataLine {
                        try {
                            line.open(format)
                            return line
                        } catch (failure: Exception) {
                            runCatching { line.close() }
                            throw failure
                        }
                    }
                    if (targetMixerName != null) {
                        val preferred = runCatching {
                            val mixer = AudioSystem.getMixerInfo().first { it.name == targetMixerName }
                            open(AudioSystem.getMixer(mixer).getLine(info) as SourceDataLine)
                        }.getOrNull()
                        if (preferred != null) return preferred
                    }
                    return open(AudioSystem.getLine(info) as SourceDataLine)
                }

                var outCh = safeCh
                var outSr = safeSr
                val monoFormat = AudioFormat(outSr.toFloat(), 16, outCh, true, false)
                val line = try {
                    openLineFor(monoFormat)
                } catch (_: Exception) {
                    if (outCh == 1) {
                        outCh = 2
                        openLineFor(AudioFormat(outSr.toFloat(), 16, 2, true, false))
                    } else {
                        throw IllegalStateException("No audio line available for $monoFormat")
                    }
                }
                val accepted = synchronized(this@JvmTrXsAudioBackend) {
                    if (released || playGen.get() != gen) {
                        false
                    } else {
                        activeLine = line
                        true
                    }
                }
                try {
                    if (!accepted) return@runCatching
                    line.start()
                    streamPreviewPcm(snapshot, safeCh, outCh, safeGain,
                        { !released && playGen.get() == gen }, line::write)
                    if (playGen.get() == gen) line.drain()
                } finally {
                    runCatching { line.stop() }
                    runCatching { line.close() }
                    synchronized(this@JvmTrXsAudioBackend) {
                        if (activeLine === line) activeLine = null
                    }
                }
            }.onFailure { err ->
                if (playGen.get() == gen) {
                    done?.completeExceptionally(err)
                    System.err.println("404BOOM audio fallback error: ${err.message}")
                }
            }
            done?.complete(Unit)
        }
        return true
    }

    override fun playRomPreview(padId: String, tune: Int, decay: Int, level: Int) {
        val sr = 44100
        val frames = (sr * 0.25).roundToInt()
        val pcm = ShortArray(frames)
        val freq = 110.0 * 2.0.pow(tune / 100.0)
        val decaySec = 0.08 + (decay.coerceIn(0, 127) / 127.0) * 0.35
        for (i in 0 until frames) {
            val t = i / sr.toDouble()
            val env = exp(-t / decaySec)
            val s = tanh(sin(2.0 * PI * freq * t) * 1.4) * env
            pcm[i] = (s * 24000.0).roundToInt().coerceIn(-32768, 32767).toShort()
        }
        play(pcm, sampleRate = sr, channels = 1, gain = level.coerceIn(0, 127) / 127f)
    }

    @Synchronized
    override fun stop() {
        playGen.incrementAndGet()
        stopActiveLine()
    }

    @Synchronized
    override fun release() {
        released = true
        stop()
        executor.shutdownNow()
    }

    private fun stopActiveLine() {
        streamingDone?.complete(Unit)
        streamingDone = null
        val line = activeLine ?: return
        activeLine = null
        runCatching { line.stop() }
        runCatching { line.flush() }
        runCatching { line.close() }
    }
}

