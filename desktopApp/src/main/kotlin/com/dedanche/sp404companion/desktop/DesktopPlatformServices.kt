package com.dedanche.sp404companion.desktop

import com.dedanche.sp404companion.core.audio.DecodedAudio
import com.dedanche.sp404companion.core.audio.PcmResampler
import com.dedanche.sp404companion.core.audio.WavFileDecoder
import com.dedanche.sp404companion.core.audio.generateWaveformPeaks
import com.dedanche.sp404companion.core.seq.SeqAddress
import com.dedanche.sp404companion.core.seq.SeqMidiInputBackend
import com.dedanche.sp404companion.core.seq.SeqMidiInputParser
import com.dedanche.sp404companion.core.storage.AudioDecoderBackend
import com.dedanche.sp404companion.core.storage.KeyValueStore
import com.dedanche.sp404companion.core.storage.PlatformDocumentSink
import com.dedanche.sp404companion.core.storage.PlatformDocumentSource
import com.dedanche.sp404companion.core.storage.PlatformPaths
import com.dedanche.sp404companion.core.storage.UsbPowerBackend
import com.dedanche.sp404companion.core.trxs.TrXsAudioBackend
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger
import java.util.prefs.Preferences
import javax.sound.midi.MidiDevice
import javax.sound.midi.MidiMessage
import javax.sound.midi.MidiSystem
import javax.sound.midi.Receiver
import javax.sound.midi.ShortMessage
import javax.sound.sampled.AudioFormat
import javax.sound.sampled.AudioSystem
import javax.sound.sampled.DataLine
import javax.sound.sampled.SourceDataLine
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.tanh

object DesktopPaths {
    fun create(): PlatformPaths {
        val home = File(System.getProperty("user.home"), ".404boom")
        val filesDir = File(home, "files").apply { mkdirs() }
        val cacheDir = File(home, "cache").apply { mkdirs() }
        return PlatformPaths(filesDir = filesDir, cacheDir = cacheDir)
    }
}

class DesktopKeyValueStore(namespace: String) : KeyValueStore {
    private val prefs: Preferences = Preferences.userRoot()
        .node("com/dedanche/sp404companion")
        .node(namespace.replace(Regex("[^A-Za-z0-9_-]"), "_"))

    override val identityKey: Any = "desktop:$namespace"

    override fun all(): Map<String, Any?> {
        val keys = runCatching { prefs.keys() }.getOrDefault(emptyArray())
        return buildMap(keys.size) {
            for (k in keys) {
                val raw = prefs.get(k, null) ?: continue
                put(k, decodeValue(raw))
            }
        }
    }

    override fun commit(mutations: Map<String, Any?>): Boolean {
        return runCatching {
            for ((k, v) in mutations) {
                when (v) {
                    null -> prefs.remove(k)
                    is String -> prefs.put(k, "S:$v")
                    is Int -> prefs.put(k, "I:$v")
                    is Long -> prefs.put(k, "L:$v")
                    is Float -> prefs.put(k, "F:$v")
                    is Double -> prefs.put(k, "D:$v")
                    is Boolean -> prefs.put(k, "B:$v")
                    else -> prefs.put(k, "S:$v")
                }
            }
            prefs.flush()
            true
        }.getOrDefault(false)
    }

    private fun decodeValue(raw: String): Any? = when {
        raw.startsWith("S:") -> raw.substring(2)
        raw.startsWith("I:") -> raw.substring(2).toIntOrNull()
        raw.startsWith("L:") -> raw.substring(2).toLongOrNull()
        raw.startsWith("F:") -> raw.substring(2).toFloatOrNull()
        raw.startsWith("D:") -> raw.substring(2).toDoubleOrNull()
        raw.startsWith("B:") -> raw.substring(2).toBooleanStrictOrNull()
        else -> raw
    }
}

class FileDocumentSource(private val file: File) : PlatformDocumentSource {
    override val displayName: String get() = file.name
    override val sizeBytes: Long? get() = if (file.exists()) file.length() else null
    override fun openInputStream(): InputStream? = if (file.isFile) FileInputStream(file) else null
}

class FileDocumentSink(private val file: File) : PlatformDocumentSink {
    override fun openOutputStream(): OutputStream? {
        file.parentFile?.mkdirs()
        return FileOutputStream(file)
    }
}

class JvmAudioDecoder : AudioDecoderBackend {
    override suspend fun decode(source: PlatformDocumentSource): Result<DecodedAudio> = withContext(Dispatchers.IO) {
        runCatching {
            val stream = source.openInputStream()
                ?: error("Cannot open audio source: ${source.displayName}")
            val bytes = stream.use { it.readBytes() }
            WavFileDecoder.decodeOrNull(bytes) { }?.let { return@runCatching it }

            AudioSystem.getAudioInputStream(ByteArrayInputStream(bytes)).use { ais ->
                val baseFormat = ais.format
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
                    val rawBytes = pcmStream.readBytes()
                    val channels = targetFormat.channels.coerceAtLeast(1)
                    val totalShorts = rawBytes.size / 2
                    val frames = totalShorts / channels
                    val mono = ShortArray(frames)
                    val buf = ByteBuffer.wrap(rawBytes).order(ByteOrder.LITTLE_ENDIAN)
                    for (f in 0 until frames) {
                        var sum = 0
                        for (c in 0 until channels) sum += buf.short.toInt()
                        mono[f] = (sum / channels).coerceIn(-32768, 32767).toShort()
                    }
                    val sr = targetFormat.sampleRate.roundToInt().coerceIn(8000, 192000)
                    val resampled = if (sr == 48000) mono else PcmResampler.resample(mono, 1, sr, 48000)
                    DecodedAudio(
                        pcmData = resampled,
                        channels = 1,
                        sampleRate = 48000,
                        totalFrames = resampled.size,
                        durationMs = (resampled.size * 1000L) / 48000L,
                        peaks = generateWaveformPeaks(resampled, 1, 200)
                    )
                }
            }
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

    override fun play(audio: ShortArray, sampleRate: Int, channels: Int, gain: Float) {
        if (audio.isEmpty() || released) return
        val safeSr = sampleRate.coerceIn(8000, 96000)
        val safeCh = channels.coerceIn(1, 2)
        val safeGain = gain.coerceIn(0f, 1.5f)
        val snapshot = audio.clone()
        val gen = playGen.incrementAndGet()
        stopActiveLine()
        executor.execute {
            if (released || playGen.get() != gen) return@execute
            runCatching {
                val format = AudioFormat(safeSr.toFloat(), 16, safeCh, true, false)
                val info = DataLine.Info(SourceDataLine::class.java, format)
                val line = AudioSystem.getLine(info) as SourceDataLine
                line.open(format)
                line.start()
                activeLine = line
                val bytes = ByteArray(snapshot.size * 2)
                for (i in snapshot.indices) {
                    val v = (snapshot[i] * safeGain).roundToInt().coerceIn(-32768, 32767)
                    bytes[i * 2] = (v and 0xFF).toByte()
                    bytes[i * 2 + 1] = ((v ushr 8) and 0xFF).toByte()
                }
                var offset = 0
                val chunk = 4096
                while (offset < bytes.size && !released && playGen.get() == gen) {
                    val len = minOf(chunk, bytes.size - offset)
                    line.write(bytes, offset, len)
                    offset += len
                }
                if (playGen.get() == gen) line.drain()
                line.stop()
                line.close()
                if (activeLine === line) activeLine = null
            }
        }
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

    override fun stop() {
        playGen.incrementAndGet()
        stopActiveLine()
    }

    override fun release() {
        released = true
        stop()
        executor.shutdownNow()
    }

    private fun stopActiveLine() {
        runCatching {
            activeLine?.let {
                it.stop()
                it.flush()
                it.close()
            }
            activeLine = null
        }
    }
}

class JvmMidiService {
    data class MidiPort(val name: String, val vendor: String, val info: MidiDevice.Info)

    fun listOutputPorts(): List<MidiPort> =
        MidiSystem.getMidiDeviceInfo().mapNotNull { info ->
            runCatching {
                val dev = MidiSystem.getMidiDevice(info)
                if (dev.maxReceivers != 0) MidiPort(info.name ?: "MIDI Out", info.vendor ?: "", info) else null
            }.getOrNull()
        }

    fun sendNoteOn(port: MidiPort, channel: Int, note: Int, velocity: Int): Boolean =
        runCatching {
            val dev = MidiSystem.getMidiDevice(port.info)
            val wasOpen = dev.isOpen
            if (!wasOpen) dev.open()
            try {
                val msg = ShortMessage(ShortMessage.NOTE_ON, channel.coerceIn(0, 15), note.coerceIn(0, 127), velocity.coerceIn(1, 127))
                dev.receiver.send(msg, -1L)
                true
            } finally {
                if (!wasOpen) dev.close()
            }
        }.getOrDefault(false)
}

class JvmSeqMidiInputBackend(
    private val onNoteOn: (address: SeqAddress, velocity: Int, timestampNs: Long) -> Unit
) : SeqMidiInputBackend {
    private val _connectedDevices = MutableStateFlow<List<String>>(emptyList())
    override val connectedDevices: StateFlow<List<String>> = _connectedDevices.asStateFlow()
    private val openDevices = mutableListOf<MidiDevice>()
    private val parser = SeqMidiInputParser(onNoteOn)

    override fun start() {
        close()
        val names = mutableListOf<String>()
        for (info in MidiSystem.getMidiDeviceInfo()) {
            runCatching {
                val dev = MidiSystem.getMidiDevice(info)
                if (dev.maxTransmitters != 0) {
                    dev.open()
                    dev.transmitter.receiver = object : Receiver {
                        override fun send(message: MidiMessage, timeStamp: Long) {
                            val bytes = message.message
                            parser.feed(bytes, 0, bytes.size, System.nanoTime())
                        }
                        override fun close() {}
                    }
                    openDevices += dev
                    names += (info.name ?: "MIDI In")
                }
            }
        }
        _connectedDevices.value = names
    }

    override fun close() {
        openDevices.forEach { runCatching { it.close() } }
        openDevices.clear()
        _connectedDevices.value = emptyList()
    }
}

class DesktopUsbPowerBackend : UsbPowerBackend {
    private val _warning = MutableStateFlow(false)
    override val isPowerDrainWarningActive: StateFlow<Boolean> = _warning.asStateFlow()
    override fun checkConnectedDevices() {}
    override fun dismissWarning() { _warning.value = false }
    override fun cleanup() {}
}
