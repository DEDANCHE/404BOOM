package com.dedanche.sp404companion.desktop

import com.dedanche.sp404companion.core.audio.DecodedAudio
import com.dedanche.sp404companion.core.audio.KitPad
import com.dedanche.sp404companion.core.audio.KitShapingConfig
import com.dedanche.sp404companion.core.audio.PcmResampler
import com.dedanche.sp404companion.core.audio.WavFileDecoder
import com.dedanche.sp404companion.core.audio.generateWaveformPeaks
import com.dedanche.sp404companion.core.seq.SeqAddress
import com.dedanche.sp404companion.core.seq.SeqMidiInputBackend
import com.dedanche.sp404companion.core.seq.SeqMidiInputParser
import com.dedanche.sp404companion.core.storage.AudioDecoderBackend
import com.dedanche.sp404companion.core.storage.BatchBankEntry
import com.dedanche.sp404companion.core.storage.KeyValueStore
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.io.File
import com.dedanche.sp404companion.core.storage.PcmStorageIo
import java.util.Locale
import java.util.Properties
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import kotlinx.coroutines.ensureActive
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

    private val file = File(DesktopPaths.create().filesDir, "preferences-" + namespace.replace(Regex("[^A-Za-z0-9_-]"), "_") + ".properties")
    override val identityKey: Any = file.absolutePath
    private val lock = file.absolutePath.intern()

    private fun readValues(): Properties = Properties().apply {
        if (file.isFile) file.inputStream().use { load(it) }
        else for (key in prefs.keys()) prefs.get(key, null)?.let { setProperty(key, it) }
    }

    override fun all(): Map<String, Any?> = synchronized(lock) {
        val values = readValues()
        values.stringPropertyNames().associateWith { decodeValue(values.getProperty(it)) }
    }

    override fun commit(mutations: Map<String, Any?>): Boolean = synchronized(lock) {
        runCatching {
            val values = readValues()
            for ((key, value) in mutations) {
                val encoded = when (value) {
                    null -> null
                    is Int -> "I:$value"
                    is Long -> "L:$value"
                    is Float -> "F:$value"
                    is Double -> "D:$value"
                    is Boolean -> "B:$value"
                    else -> "S:$value"
                }
                if (encoded == null) values.remove(key) else values.setProperty(key, encoded)
            }
            val buffer = java.io.ByteArrayOutputStream()
            values.store(buffer, null)
            PcmStorageIo.writeAtomicBytes(file, buffer.toByteArray())
        }.isSuccess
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

class FileZipDestination(val file: File) : PlatformZipDestination {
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

class JvmSp404UsbBackend(
    private val prefs: KeyValueStore
) : Sp404UsbBackend {
    private val _unverifiedZipCount = MutableStateFlow(0)
    override val unverifiedZipCount: StateFlow<Int> = _unverifiedZipCount.asStateFlow()
    private val seqLock = Any()

    private fun reserveSeq(count: Int): Long {
        if (count <= 0) return 1L
        synchronized(seqLock) {
            val start = ((prefs.all()["export_wav_seq"] as? Number)?.toLong() ?: 0L) + 1L
            prefs.commit(mapOf("export_wav_seq" to (start + count - 1L)))
            return start
        }
    }

    override suspend fun recoverLocalZipExports() {}
    override suspend fun dismissUnverifiedZipWarning(): Boolean {
        _unverifiedZipCount.value = 0
        return true
    }

    override suspend fun <T> publishLocalZip(destination: PlatformZipDestination, render: (OutputStream) -> T): T =
        withContext(Dispatchers.IO) {
            val target = (destination as? FileZipDestination)?.file?.absoluteFile
                ?: error("Invalid ZIP destination")
            val staged = Files.createTempFile(checkNotNull(target.parentFile).toPath(), ".404boom-", ".zip")
            try {
                val result = FileOutputStream(staged.toFile()).use { file ->
                    val output = file.buffered()
                    val shield = object : java.io.FilterOutputStream(output) {
                        override fun write(bytes: ByteArray, offset: Int, length: Int) = out.write(bytes, offset, length)
                        override fun close() = flush()
                    }
                    render(shield).also {
                        output.flush()
                        file.fd.sync()
                    }
                }
                ensureActive()
                Files.move(staged, target.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
                result
            } finally {
                Files.deleteIfExists(staged)
            }
        }

    override suspend fun discardUnusedZip(destination: PlatformZipDestination): Boolean = false

    override fun findSp404SamplerDevice(): UsbSamplerDevice? = null
    override fun hasPermission(device: UsbSamplerDevice): Boolean = false

    override suspend fun inspectHardwareBank(
        device: UsbSamplerDevice, projectNum1Based: Int, bankChar: Char
    ): Result<List<Sp404UsbProtocol.ParsedPadBlockMetadata>> = Result.failure(UnsupportedOperationException("Desktop USB direct mode unavailable; use SD folder/ZIP"))

    override suspend fun exportPatternBin(
        device: UsbSamplerDevice, projectNum1Based: Int, slotIndex: Int, patternBytes: ByteArray, allowOverwrite: Boolean
    ): Result<Unit> = Result.failure(UnsupportedOperationException("Desktop USB direct mode unavailable; use .BIN file export"))

    override suspend fun importPatternBin(
        device: UsbSamplerDevice, projectNum1Based: Int, slotIndex: Int, maxBytes: Int
    ): Result<ByteArray> = Result.failure(UnsupportedOperationException("Desktop USB direct mode unavailable; use .BIN file import"))

    override suspend fun exportBatchBanks(
        device: UsbSamplerDevice, projectNum1Based: Int, entries: List<BatchBankEntry>,
        mode: UsbExportTarget, busFxMode: BusFxRoutingMode, exportStereo: Boolean,
        batchExportId: String, onSdBankVerified: (Char, String) -> Unit, onProgress: (Int, Int, String) -> Unit
    ): Result<Unit> = Result.failure(UnsupportedOperationException("Desktop USB direct mode unavailable; use Batch ZIP/Folder export"))

    override suspend fun exportBank(
        device: UsbSamplerDevice, projectNum1Based: Int, targetBank: Char, pads: List<KitPad>,
        mode: UsbExportTarget, busFxMode: BusFxRoutingMode, is808Kit: Boolean,
        suggestedBpm: Int, genreTag: String,
        exportStereo: Boolean,
        onSdBankVerified: (Char, String) -> Unit, onProgress: (Int, Int, String) -> Unit
    ): Result<Unit> = Result.failure(UnsupportedOperationException("Desktop USB direct mode unavailable; use ZIP/Folder export"))

    override fun exportBatchLocalZip(
        outputStream: OutputStream, projectNum1Based: Int, entries: List<BatchBankEntry>,
        formats: Set<WavBitFormat>, exportStereo: Boolean
    ) = Sp404LocalZipBuilder.exportBatchLocalZip(outputStream, projectNum1Based, entries, formats, exportStereo, ::reserveSeq)

    override fun exportLocalZip(
        outputStream: OutputStream, bankChar: Char, genreTag: String, suggestedBpm: Int,
        pads: List<KitPad>, formats: Set<WavBitFormat>, engineTag: String,
        exportStereo: Boolean, shapingConfig: KitShapingConfig?
    ) = Sp404LocalZipBuilder.exportLocalZip(outputStream, bankChar, genreTag, suggestedBpm, pads, formats, engineTag, exportStereo, shapingConfig, ::reserveSeq)

    override suspend fun exportUnzippedToFolder(
        folder: PlatformFolderDestination, folderName: String, bankChar: Char, genreTag: String,
        suggestedBpm: Int, pads: List<KitPad>, formats: Set<WavBitFormat>, engineTag: String,
        exportStereo: Boolean, shapingConfig: KitShapingConfig?
    ): Int = withContext(Dispatchers.IO) {
        val root = (folder as? FileFolderDestination)?.dir ?: error("Invalid folder destination")
        val targetDir = File(root, folderName).apply { mkdirs() }
        val activeFormats = WavBitFormat.normalizeExports(formats).ifEmpty { setOf(WavBitFormat.PCM_16BIT) }.toList()
        val multiFmt = activeFormats.size > 1
        var seq = reserveSeq(pads.count { it.pcm.isNotEmpty() } * activeFormats.size)
        var written = 0
        pads.forEachIndexed { idx, pad ->
            if (pad.pcm.isEmpty()) return@forEachIndexed
            val wavs = Sp404LocalZipBuilder.encodePadWavs(pad, pads, activeFormats, exportStereo, shapingConfig, "$bankChar/$genreTag", idx)
            for (fmt in activeFormats) {
                val outDir = if (multiFmt) File(targetDir, fmt.folderName).apply { mkdirs() } else targetDir
                val name = Sp404LocalZipBuilder.formatExportWavName(engineTag, pad, idx, seq++)
                File(outDir, name).writeBytes(checkNotNull(wavs[fmt]))
                written++
            }
        }
        File(targetDir, "README.txt").writeText(
            Sp404LocalZipBuilder.buildKitReadme(bankChar, genreTag, suggestedBpm, pads, activeFormats, exportStereo)
        )
        written
    }

    override suspend fun exportBatchUnzippedToFolder(
        folder: PlatformFolderDestination, projectNum1Based: Int, entries: List<BatchBankEntry>,
        formats: Set<WavBitFormat>, exportStereo: Boolean, batchExportId: String?
    ): Int = withContext(Dispatchers.IO) {
        var total = 0
        for (entry in entries) {
            total += exportUnzippedToFolder(
                folder, "BANK_${entry.bankChar}_${entry.engineTag}_${entry.seedHex}",
                entry.bankChar, entry.genreLabel, entry.suggestedBpm, entry.pads,
                formats, entry.engineTag, exportStereo, entry.shapingConfig
            )
        }
        total
    }

    override suspend fun pullProjectSmpBankFromFolder(
        folder: PlatformFolderDestination, bankChar: Char, maxPcmBytes: Int
    ): PulledSmpBank = withContext(Dispatchers.IO) {
        require(maxPcmBytes >= 0 && bankChar in 'A'..'J')
        val root = (folder as? FileFolderDestination)?.dir ?: error("Invalid folder")
        val bankNum = (bankChar - 'A') + 1
        val pattern = Regex("^BANK${bankNum}-(\\d{2})\\.SMP$", RegexOption.IGNORE_CASE)
        val foundFiles = mutableMapOf<Int, File>()
        var bankDirectory: File? = null
        fun scan(dir: File, depth: Int) {
            ensureActive()
            if (depth > 2) return
            for (file in dir.listFiles() ?: error("Cannot read selected folder")) {
                if (Files.isSymbolicLink(file.toPath())) continue
                if (file.isDirectory && (depth == 0 || file.name.equals("SMPL", true))) scan(file, depth + 1)
                if (!file.isFile) continue
                val index = pattern.matchEntire(file.name)?.groupValues?.get(1)?.toIntOrNull()?.minus(1) ?: continue
                if (index !in 0..15) continue
                check(bankDirectory == null || bankDirectory == dir) { "Select one project's SMPL folder" }
                bankDirectory = dir
                check(foundFiles.putIfAbsent(index, file) == null) { "Duplicate sample for pad ${index + 1}" }
            }
        }
        scan(root, 0)
        val rejectedPads = mutableListOf<Int>()
        var remainingPcmBytes = maxPcmBytes
        val pads = (0 until 16).map { padIdx ->
            kotlin.coroutines.coroutineContext.ensureActive()
            val sampleFile = foundFiles[padIdx]
            val bytes = sampleFile?.let {
                try {
                    it.inputStream().use { stream -> PcmStorageIo.readBoundedBytes(stream, 16 * 1024 * 1024) }
                } catch (_: java.io.IOException) {
                    null
                } catch (_: SecurityException) {
                    null
                }
            }
            val parsed = bytes?.let {
                try {
                    Sp404UsbProtocol.parseRfwvSmp(it, remainingPcmBytes)
                } catch (_: IllegalArgumentException) {
                    null
                }
            }
            if (parsed == null) {
                if (sampleFile != null) rejectedPads.add(padIdx + 1)
                KitPad(padIndex = padIdx, name = "---", pcm = ShortArray(0))
            } else {
                val stereoPcm = parsed.pcm.takeIf { parsed.channels == 2 }
                val monoPcm = stereoPcm?.let { interleaved ->
                    ShortArray(interleaved.size / 2) { frame ->
                        ((interleaved[frame * 2].toInt() + interleaved[frame * 2 + 1].toInt()) / 2).toShort()
                    }
                } ?: parsed.pcm
                remainingPcmBytes -= (monoPcm.size + (stereoPcm?.size ?: 0)) * Short.SIZE_BYTES
                KitPad(
                    padIndex = padIdx,
                    name = "SP_${bankChar}%02d".format(Locale.ROOT, padIdx + 1),
                    pcm = monoPcm,
                    stereoPcm = stereoPcm
                )
            }
        }
        PulledSmpBank(pads, rejectedPads)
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

class JvmSp404MidiBackend(
    private val midiService: JvmMidiService = JvmMidiService()
) : Sp404MidiBackend {
    @Volatile
    private var selectedPort: JvmMidiService.MidiPort? = null

    override fun ensureConnected() {
        val ports = midiService.listOutputPorts()
        selectedPort = ports.firstOrNull {
            it.name.contains("SP-404", ignoreCase = true) ||
                it.name.contains("Roland", ignoreCase = true)
        } ?: ports.firstOrNull()
    }

    override fun disconnect() {
        selectedPort = null
    }

    override fun sendCc(channel0Based: Int, ccNumber: Int, value: Int) {
        val port = selectedPort ?: return
        runCatching {
            val dev = MidiSystem.getMidiDevice(port.info)
            val wasOpen = dev.isOpen
            if (!wasOpen) dev.open()
            try {
                dev.receiver.send(
                    ShortMessage(ShortMessage.CONTROL_CHANGE, channel0Based.coerceIn(0, 15), ccNumber.coerceIn(0, 127), value.coerceIn(0, 127)),
                    -1L
                )
            } finally {
                if (!wasOpen) dev.close()
            }
        }
    }

    override fun setBusFxEnabled(bus: Sp404FxBus, enabled: Boolean) {
        sendCc(bus.midiChannel0, 83, if (enabled) 127 else 0)
    }

    override fun setBusFxParam(bus: Sp404FxBus, paramIndex1To6: Int, value: Int) {
        val cc = when (paramIndex1To6) {
            1 -> 16; 2 -> 17; 3 -> 18; 4 -> 19; 5 -> 80; 6 -> 81; else -> return
        }
        sendCc(bus.midiChannel0, cc, value)
    }

    override fun setBankVolume(bankIndex: Int, level0To127: Int) {
        sendCc(bankIndex.coerceIn(0, 9), 7, level0To127)
    }

    override fun triggerChromatic(note: Int, velocity: Int) {
        val port = selectedPort ?: return
        midiService.sendNoteOn(port, 15, note.coerceIn(24, 96), velocity.coerceIn(1, 127))
    }

    override fun triggerPad(padIndex: Int, bankIndex: Int, velocity: Int, presentationNs: Long) {
        val port = selectedPort ?: return
        midiService.sendNoteOn(port, bankIndex.coerceIn(0, 9), 36 + padIndex.coerceIn(0, 15), velocity.coerceIn(1, 127))
    }

    override fun startMidiClock(bpm: Int) {}
    override fun updateMidiClockBpm(bpm: Int) {}
    override fun stopMidiClock() {}
    override fun close() { disconnect() }
}

class JvmTrXsMidiBackend : TrXsMidiBackend {
    override fun listMidiDevices(): List<TrXsMidiDevice> = emptyList()

    override fun uploadKitToHardware(
        device: TrXsMidiDevice, sourceKit: KitData, targetSlot: Int,
        progressCallback: (Float, String) -> Unit, completionCallback: (Boolean, String) -> Unit
    ) = completionCallback(false, "USE TR-XS SD KIT EXPORT ON DESKTOP")

    override fun requestHardwareKit(
        device: TrXsMidiDevice, machine: MachineType, targetSlot: Int,
        progressCallback: (Float, String) -> Unit, completionCallback: (Boolean, KitData?, String) -> Unit
    ) = completionCallback(false, null, "OPEN A .T8K OR .T6K KIT ON DESKTOP")
}

class DesktopUsbPowerBackend : UsbPowerBackend {
    private val _warning = MutableStateFlow(false)
    override val isPowerDrainWarningActive: StateFlow<Boolean> = _warning.asStateFlow()
    override fun checkConnectedDevices() {}
    override fun dismissWarning() { _warning.value = false }
    override fun cleanup() {}
}
