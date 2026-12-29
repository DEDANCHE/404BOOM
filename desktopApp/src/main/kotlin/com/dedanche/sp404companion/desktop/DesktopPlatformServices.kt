package com.dedanche.sp404companion.desktop

import com.dedanche.sp404companion.core.audio.AudioPlatformBridge
import com.dedanche.sp404companion.core.audio.DecodedAudio
import com.dedanche.sp404companion.core.audio.GrooveTempo
import com.dedanche.sp404companion.core.audio.KitPad
import com.dedanche.sp404companion.core.audio.KitShapingConfig
import com.dedanche.sp404companion.core.audio.NativeAudio
import com.dedanche.sp404companion.core.audio.PcmResampler
import com.dedanche.sp404companion.core.audio.PreviewAudioRouting
import com.dedanche.sp404companion.core.audio.WavFileDecoder
import com.dedanche.sp404companion.core.audio.generateWaveformPeaks
import com.dedanche.sp404companion.core.seq.SeqAddress
import com.dedanche.sp404companion.core.seq.SeqMidiInputBackend
import com.dedanche.sp404companion.core.seq.SeqMidiInputParser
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
import javax.sound.midi.Sequencer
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


object DesktopPaths {
    fun create(): PlatformPaths {
        val home = File(System.getProperty("user.home"), ".404boom")
        val filesDir = File(home, "files").apply { mkdirs() }
        val cacheDir = File(home, "cache").apply { mkdirs() }
        return PlatformPaths(filesDir = filesDir, cacheDir = cacheDir)
    }
}

class DesktopAudioPlatformBridge(
    private val fallbackAudio: JvmTrXsAudioBackend,
    private val prefs: KeyValueStore? = null
) : AudioPlatformBridge {
    @Volatile
    private var preferredDeviceName: String? = (prefs?.all()?.get("audio_out_device") as? String)?.takeIf { it.isNotBlank() }

    init {
        fallbackAudio.setPreferredMixerName(preferredDeviceName)
    }

    override fun listOutputDevices(): List<String> {
        if (NativeAudio.isAvailable) {
            val nativeDevices = runCatching { NativeAudio.outputDevices().toList() }.getOrNull()
            if (!nativeDevices.isNullOrEmpty()) return nativeDevices
        }
        return runCatching {
            val lineInfo = DataLine.Info(SourceDataLine::class.java, null)
            AudioSystem.getMixerInfo().mapNotNull { info ->
                runCatching {
                    if (AudioSystem.getMixer(info).isLineSupported(lineInfo)) info.name else null
                }.getOrNull()
            }.distinct()
        }.getOrDefault(emptyList())
    }

    override fun selectedOutputDeviceName(): String? = preferredDeviceName

    override fun selectOutputDevice(deviceName: String?) {
        preferredDeviceName = deviceName?.takeIf { it.isNotBlank() }
        fallbackAudio.setPreferredMixerName(preferredDeviceName)
        prefs?.commit(mapOf("audio_out_device" to preferredDeviceName))
    }

    override fun preferredOutputDeviceId(routingMode: PreviewAudioRouting): Int {
        val target = preferredDeviceName ?: return 0
        val idx = listOutputDevices().indexOf(target)
        return if (idx >= 0) idx + 1 else 0
    }

    override suspend fun playStreaming(
        pcm: ShortArray,
        sampleRate: Int,
        channels: Int,
        gain: Float,
        routingMode: PreviewAudioRouting
    ) {
        fallbackAudio.playAndWait(pcm, sampleRate, channels, gain)
    }
}

private val desktopKvLocks = java.util.concurrent.ConcurrentHashMap<String, Any>()

class DesktopKeyValueStore(paths: PlatformPaths, namespace: String) : KeyValueStore {
    private val safeNamespace = namespace.replace(Regex("[^A-Za-z0-9_-]"), "_")
    private val atomicFile = JvmAtomicFile(File(File(paths.filesDir, "prefs"), "$safeNamespace.json"))
    // Multiple services can open the same preferences file.
    private val lock = desktopKvLocks.computeIfAbsent(atomicFile.baseFile.canonicalPath) { Any() }
    override val identityKey: Any = lock

    private fun readJsonLocked(): JSONObject {
        if (!atomicFile.exists()) return JSONObject()
        return JSONObject(atomicFile.openRead().bufferedReader().use { it.readText() })
    }

    override fun all(): Map<String, Any?> = synchronized(lock) {
        // Default on read, but never overwrite an unreadable project on commit.
        val json = runCatching { readJsonLocked() }.getOrElse { JSONObject() }
        val keys = json.keys()
        buildMap(json.length()) {
            while (keys.hasNext()) {
                val k = keys.next()
                val raw = json.optString(k, null) ?: continue
                put(k, decodeValue(raw))
            }
        }
    }

    override fun commit(mutations: Map<String, Any?>): Boolean = synchronized(lock) {
        runCatching {
            val json = readJsonLocked()
            for ((k, v) in mutations) {
                when (v) {
                    null -> json.remove(k)
                    is String -> json.put(k, "S:$v")
                    is Int -> json.put(k, "I:$v")
                    is Long -> json.put(k, "L:$v")
                    is Float -> json.put(k, "F:$v")
                    is Double -> json.put(k, "D:$v")
                    is Boolean -> json.put(k, "B:$v")
                    else -> json.put(k, "S:$v")
                }
            }
            val bytes = json.toString().toByteArray(Charsets.UTF_8)
            var stream: FileOutputStream? = null
            try {
                stream = atomicFile.startWrite()
                stream.write(bytes)
                atomicFile.finishWrite(stream)
            } catch (e: Exception) {
                atomicFile.failWrite(stream)
                throw e
            }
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

class FileZipDestination(val file: File, val verifyVault: Boolean = false) : PlatformZipDestination {
    override val destinationKey: String get() = file.absolutePath
    override fun openOutputStream(): OutputStream? {
        file.parentFile?.mkdirs()
        return FileOutputStream(file)
    }
}

class FileFolderDestination(val dir: File) : PlatformFolderDestination {
    override val displayName: String get() = dir.name.ifBlank { "FOLDER" }
}

class FileFolderSource(val dir: File) : PlatformFolderSource {
    override val displayName: String get() = dir.name.ifBlank { "FOLDER" }
    override suspend fun listAudioFiles(
        supportedExtensions: Set<String>,
        maxBytes: Long
    ): Pair<List<PlatformDocumentSource>, Int> {
        val files = dir.listFiles()?.filter { it.isFile }.orEmpty()
        val candidates = mutableListOf<PlatformDocumentSource>()
        var rejected = 0
        for (f in files) {
            val lower = f.name.lowercase()
            if (supportedExtensions.none { lower.endsWith(it) }) continue
            if (f.length() > maxBytes) {
                rejected++
                continue
            }
            candidates += FileDocumentSource(f)
        }
        return candidates to rejected
    }
}


class DesktopUsbPowerBackend : UsbPowerBackend {
    private val _warning = MutableStateFlow(false)
    override val isPowerDrainWarningActive: StateFlow<Boolean> = _warning.asStateFlow()
    override fun checkConnectedDevices() {}
    override fun dismissWarning() { _warning.value = false }
    override fun cleanup() {}
}
