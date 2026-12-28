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

class JvmSp404UsbBackend(
    private val prefs: KeyValueStore
) : Sp404UsbBackend {
    private val _unverifiedZipCount = MutableStateFlow(0)
    override val unverifiedZipCount: StateFlow<Int> = _unverifiedZipCount.asStateFlow()
    private val seqLock = Any()

    override fun reserveSlicerSequence(count: Int) = reserveSeq(count)

    private fun reserveSeq(count: Int): Long {
        if (count <= 0) return 1L
        synchronized(seqLock) {
            val start = ((prefs.all()["export_wav_seq"] as? Number)?.toLong() ?: 0L) + 1L
            check(prefs.commit(mapOf("export_wav_seq" to (start + count - 1L)))) { "Failed to persist WAV export sequence" }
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
            val zipDestination = destination as? FileZipDestination ?: error("Invalid ZIP destination")
            val target = zipDestination.file.absoluteFile
            target.parentFile?.mkdirs()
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
                val vault = zipDestination.verifyVault
                if (vault) {
                    java.util.zip.ZipFile(staged.toFile()).use { zip ->
                        check(zip.getEntry("vault_index.json") != null) { "Missing vault index" }
                        val buffer = ByteArray(65536)
                        for (entry in zip.entries().asSequence()) {
                            ensureActive()
                            val crc = java.util.zip.CRC32()
                            zip.getInputStream(entry).use { input ->
                                while (true) {
                                    val n = input.read(buffer)
                                    if (n < 0) break
                                    crc.update(buffer, 0, n)
                                }
                            }
                            check(crc.value == entry.crc) { "Vault entry verification failed" }
                        }
                    }
                }
                ensureActive()
                try {
                    Files.move(staged, target.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
                } catch (_: java.nio.file.AtomicMoveNotSupportedException) {
                    if (vault) Files.move(staged, target.toPath())
                    else Files.move(staged, target.toPath(), StandardCopyOption.REPLACE_EXISTING)
                }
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

    private val windowsReservedFolderRegex = Regex("^(CON|PRN|AUX|NUL|COM[1-9]|LPT[1-9])(\\..*)?$", RegexOption.IGNORE_CASE)

    private fun sanitizeFolderName(raw: String): String {
        val cleaned = raw
            .replace('\\', '_')
            .replace('/', '_')
            .replace("..", "_")
            .replace(Regex("[<>:\"|?*\\u0000-\\u001F]"), "_")
            .trim()
            .trimEnd('.', ' ')
            .ifBlank { "KIT" }
        return if (windowsReservedFolderRegex.matches(cleaned)) "_$cleaned" else cleaned
    }

    private fun writeFileSynced(file: File, bytes: ByteArray) {
        FileOutputStream(file).use { out ->
            out.write(bytes)
            out.fd.sync()
        }
    }

    override suspend fun exportUnzippedToFolder(
        folder: PlatformFolderDestination, folderName: String, bankChar: Char, genreTag: String,
        suggestedBpm: Int, pads: List<KitPad>, formats: Set<WavBitFormat>, engineTag: String,
        exportStereo: Boolean, shapingConfig: KitShapingConfig?
    ): Int = withContext(Dispatchers.IO) {
        val root = (folder as? FileFolderDestination)?.dir ?: error("Invalid folder destination")
        root.mkdirs()
        val safeName = sanitizeFolderName(folderName)
        val rootCanon = root.canonicalFile.toPath()
        var targetDir = File(root, safeName)
        var suffix = 2
        while (targetDir.exists()) {
            targetDir = File(root, "${safeName}_$suffix")
            suffix++
        }
        require(targetDir.canonicalFile.toPath().startsWith(rootCanon)) { "Export folder escapes destination root" }
        val stagingDir = File(root, ".tmp_${safeName}_${java.util.UUID.randomUUID()}")
        require(stagingDir.canonicalFile.toPath().startsWith(rootCanon)) { "Staging folder escapes destination root" }
        stagingDir.mkdirs()
        val activeFormats = WavBitFormat.normalizeExports(formats).ifEmpty { setOf(WavBitFormat.PCM_16BIT) }.toList()
        val multiFmt = activeFormats.size > 1
        val createdSubDirs = linkedSetOf<File>()
        var seq = reserveSeq(pads.count { it.pcm.isNotEmpty() } * activeFormats.size)
        var written = 0
        try {
            pads.forEachIndexed { idx, pad ->
                ensureActive()
                if (pad.pcm.isEmpty()) return@forEachIndexed
                val wavs = Sp404LocalZipBuilder.encodePadWavs(pad, pads, activeFormats, exportStereo, shapingConfig, "$bankChar/$genreTag", idx)
                for (fmt in activeFormats) {
                    val outDir = if (multiFmt) File(stagingDir, fmt.folderName).apply { mkdirs(); createdSubDirs.add(this) } else stagingDir
                    val name = Sp404LocalZipBuilder.formatExportWavName(engineTag, pad, idx, seq++)
                    writeFileSynced(File(outDir, name), checkNotNull(wavs[fmt]))
                    written++
                }
            }
            writeFileSynced(
                File(stagingDir, "README.txt"),
                Sp404LocalZipBuilder.buildKitReadme(bankChar, genreTag, suggestedBpm, pads, activeFormats, exportStereo).toByteArray(Charsets.UTF_8)
            )
            for (subDir in createdSubDirs) PcmStorageIo.syncDirectory(subDir)
            PcmStorageIo.syncDirectory(stagingDir)
            try {
                Files.move(stagingDir.toPath(), targetDir.toPath(), StandardCopyOption.ATOMIC_MOVE)
            } catch (_: java.nio.file.AtomicMoveNotSupportedException) {
                Files.move(stagingDir.toPath(), targetDir.toPath())
            }
            PcmStorageIo.syncDirectory(root)
        } catch (t: Throwable) {
            stagingDir.deleteRecursively()
            throw t
        }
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
                val pcm = process.inputStream.use { PcmStorageIo.readBoundedBytes(it, 32 * 1024 * 1024) }
                    ?: error("Decoded audio exceeds 32 MB limit for '$displayName'")
                val finished = process.waitFor(30L, java.util.concurrent.TimeUnit.SECONDS)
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
                activeLine = line
                try {
                    if (released || playGen.get() != gen) return@execute
                    line.start()
                    streamPreviewPcm(snapshot, safeCh, outCh, safeGain,
                        { !released && playGen.get() == gen }, line::write)
                    if (playGen.get() == gen) line.drain()
                } finally {
                    runCatching { line.stop() }
                    runCatching { line.close() }
                    if (activeLine === line) activeLine = null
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

class JvmMidiService {
    data class MidiPort(val name: String, val vendor: String, val info: MidiDevice.Info)

    fun listOutputPorts(): List<MidiPort> =
        MidiSystem.getMidiDeviceInfo().mapNotNull { info ->
            runCatching {
                val dev = MidiSystem.getMidiDevice(info)
                if (dev !is Sequencer && dev.maxReceivers != 0) MidiPort(info.name ?: "MIDI Out", info.vendor ?: "", info) else null
            }.getOrNull()
        }

    fun sendNoteOn(port: MidiPort, channel: Int, note: Int, velocity: Int): Boolean =
        runCatching {
            val dev = MidiSystem.getMidiDevice(port.info)
            val wasOpen = dev.isOpen
            if (!wasOpen) dev.open()
            try {
                val msg = ShortMessage(ShortMessage.NOTE_ON, channel.coerceIn(0, 15), note.coerceIn(0, 127), velocity.coerceIn(1, 127))
                dev.receiver.use { it.send(msg, -1L) }
                true
            } finally {
                if (!wasOpen) dev.close()
            }
        }.getOrDefault(false)
}

internal class DesktopMidiInputReceiver(
    onNoteOn: (SeqAddress, Int, Long) -> Unit,
    onControlChange: ((Int, Int, Int) -> Unit)?,
    onPerformance: ((Int, Int, Int) -> Unit)? = null
) : Receiver {
    // Running status and partial messages belong to one physical input only.
    private val parser = SeqMidiInputParser(onNoteOn, onControlChange, onPerformance)
    @Volatile private var closed = false

    @Synchronized
    override fun send(message: MidiMessage, timeStamp: Long) {
        if (closed) return
        val bytes = message.message
        parser.feed(bytes, 0, bytes.size, System.nanoTime())
    }

    override fun close() { closed = true }
}

class JvmSeqMidiInputBackend(
    private val onNoteOn: (address: SeqAddress, velocity: Int, timestampNs: Long) -> Unit,
    private val onControlChange: ((channel0: Int, ccNumber: Int, value: Int) -> Unit)? = null,
    private val onPerformance: ((Int, Int, Int) -> Unit)? = null
) : SeqMidiInputBackend {
    private val _connectedDevices = MutableStateFlow<List<String>>(emptyList())
    override val connectedDevices: StateFlow<List<String>> = _connectedDevices.asStateFlow()
    private val inputs = mutableListOf<() -> Unit>()

    @Synchronized
    override fun start() {
        close()
        val names = mutableListOf<String>()
        for (info in MidiSystem.getMidiDeviceInfo()) {
            runCatching {
                val dev = MidiSystem.getMidiDevice(info)
                if (dev is Sequencer || dev.maxTransmitters == 0) return@runCatching
                val receiver = DesktopMidiInputReceiver(onNoteOn, onControlChange, onPerformance)
                val owned = !dev.isOpen
                var transmitter: javax.sound.midi.Transmitter? = null
                val cleanup = {
                    receiver.close()
                    runCatching { transmitter?.close() }
                    if (owned) runCatching { dev.close() }
                    Unit
                }
                try {
                    if (owned) dev.open()
                    transmitter = dev.transmitter
                    transmitter.receiver = receiver
                    inputs += cleanup
                    names += (info.name ?: "MIDI In")
                } catch (failure: Exception) {
                    cleanup()
                    throw failure
                }
            }
        }
        _connectedDevices.value = names
    }

    @Synchronized
    override fun close() {
        inputs.forEach { it() }
        inputs.clear()
        _connectedDevices.value = emptyList()
    }
}

class JvmSp404MidiBackend(
    private val midiService: JvmMidiService = JvmMidiService(),
    private val prefs: KeyValueStore? = null
) : Sp404MidiBackend {
    @Volatile
    private var selectedPort: JvmMidiService.MidiPort? = null
    @Volatile
    private var preferredPortName: String? = (prefs?.all()?.get("midi_out_port") as? String)?.takeIf { it.isNotBlank() }
    private val deviceLock = Any()
    private var openDevice: MidiDevice? = null
    private var openReceiver: Receiver? = null
    private val clockExecutor = ScheduledThreadPoolExecutor(1) { r ->
        Thread(r, "404BOOM-DesktopMidiClock").apply {
            isDaemon = true
            priority = Thread.MAX_PRIORITY
        }
    }.apply { removeOnCancelPolicy = true }
    private val clockTask = AtomicReference<ScheduledFuture<*>?>(null)
    @Volatile
    private var clockRunning = false
    @Volatile
    private var clockBpm = 120

    // The device lock also protects queued note transitions and port changes.
    private var transportGeneration = 0L
    private fun drainLocked() {
        transportGeneration++
        noteOffTasks.values.forEach { it.cancel(false) }
        noteOffTasks.clear()
        openReceiver?.let { receiver ->
            if (clockRunning) runCatching { receiver.send(ShortMessage(ShortMessage.STOP), -1L) }
            for (key in activeNotes) runCatching {
                receiver.send(ShortMessage(ShortMessage.NOTE_OFF, key ushr 8, key and 127, 0), -1L)
            }
        }
        activeNotes.clear()
    }

    private fun closeDeviceLocked() {
        drainLocked()
        runCatching { openReceiver?.close() }
        openReceiver = null
        runCatching { openDevice?.close() }
        openDevice = null
    }

    private fun openPortLocked(port: JvmMidiService.MidiPort): Receiver? {
        closeDeviceLocked()
        return runCatching {
            val dev = MidiSystem.getMidiDevice(port.info)
            if (!dev.isOpen) dev.open()
            openDevice = dev
            val receiver = dev.receiver
            openReceiver = receiver
            if (clockRunning) receiver.send(ShortMessage(ShortMessage.START), -1L)
            receiver
        }.getOrElse {
            closeDeviceLocked()
            null
        }
    }

    override fun ensureConnected() {
        val ports = midiService.listOutputPorts()
        val preferred = preferredPortName
        val chosen = if (preferred != null) {
            ports.firstOrNull { it.name == preferred }
        } else {
            ports.firstOrNull {
                it.name.contains("SP-404", ignoreCase = true) ||
                    it.name.contains("Roland", ignoreCase = true)
            } ?: ports.firstOrNull()
        }
        synchronized(deviceLock) {
            if (closed) return
            selectedPort = chosen
            if (chosen == null) {
                closeDeviceLocked()
            } else if (openDevice?.deviceInfo != chosen.info || openDevice?.isOpen != true || openReceiver == null) {
                openPortLocked(chosen)
            }
        }
    }

    override fun listOutputPorts(): List<String> = midiService.listOutputPorts().map { it.name }.distinct()

    override fun selectedOutputPortName(): String? = preferredPortName

    override fun selectOutputPort(portName: String?) {
        preferredPortName = portName?.takeIf { it.isNotBlank() }
        prefs?.commit(mapOf("midi_out_port" to preferredPortName))
        ensureConnected()
    }

    @Volatile private var closed = false
    private val activeNotes = java.util.concurrent.ConcurrentHashMap.newKeySet<Int>()

    override fun disconnect() {
        synchronized(deviceLock) {
            clockTask.getAndSet(null)?.cancel(false)
            closeDeviceLocked()
            clockRunning = false
            selectedPort = null
        }
    }

    private fun sendShortMessage(msg: ShortMessage) {
        if (closed) return
        if (selectedPort == null) ensureConnected()
        synchronized(deviceLock) {
            if (closed) return
            val port = selectedPort ?: return
            val receiver = openReceiver?.takeIf { openDevice?.isOpen == true }
                ?: openPortLocked(port)
                ?: return
            runCatching {
                receiver.send(msg, -1L)
            }.onFailure {
                closeDeviceLocked()
            }
        }
    }

    override fun sendCc(channel0Based: Int, ccNumber: Int, value: Int) {
        sendShortMessage(
            ShortMessage(
                ShortMessage.CONTROL_CHANGE,
                channel0Based.coerceIn(0, 15),
                ccNumber.coerceIn(0, 127),
                value.coerceIn(0, 127)
            )
        )
    }

    override fun setBusFxEnabled(bus: Sp404FxBus, enabled: Boolean) {
        sendCc(bus.midiChannel0, 19, if (enabled) 127 else 0)
    }

    override fun setBusFxParam(bus: Sp404FxBus, paramIndex1To6: Int, value: Int) {
        val cc = when (paramIndex1To6) {
            1 -> 16; 2 -> 17; 3 -> 18; 4 -> 80; 5 -> 81; 6 -> 82; else -> return
        }
        sendCc(bus.midiChannel0, cc, value)
    }

    override fun setBankVolume(bankIndex: Int, level0To127: Int) {
        if (bankIndex !in 0..9) return
        sendCc(bankIndex, 7, level0To127)
    }

    private val noteOffTasks = java.util.concurrent.ConcurrentHashMap<Int, java.util.concurrent.ScheduledFuture<*>>()

    private fun sendNoteWithAutoOff(channel: Int, note: Int, velocity: Int, durationMs: Long = 120L) {
        if (closed) return
        val key = (channel shl 8) or note
        synchronized(deviceLock) {
            if (closed) return
            if (selectedPort == null) ensureConnected()
            val port = selectedPort ?: return
            if (openReceiver == null || openDevice?.isOpen != true) openPortLocked(port) ?: return
            noteOffTasks.remove(key)?.cancel(false)
            if (activeNotes.remove(key)) {
                sendShortMessage(ShortMessage(ShortMessage.NOTE_OFF, channel, note, 0))
            }
            activeNotes.add(key)
            sendShortMessage(ShortMessage(ShortMessage.NOTE_ON, channel, note, velocity))
            val futureRef = java.util.concurrent.atomic.AtomicReference<java.util.concurrent.ScheduledFuture<*>?>()
            val future = runCatching {
                clockExecutor.schedule({
                    synchronized(deviceLock) {
                        val f = futureRef.get()
                        if (f != null && !noteOffTasks.remove(key, f)) return@schedule
                        if (activeNotes.remove(key)) {
                            sendShortMessage(ShortMessage(ShortMessage.NOTE_OFF, channel, note, 0))
                        }
                    }
                }, durationMs, java.util.concurrent.TimeUnit.MILLISECONDS)
            }.getOrNull() ?: return
            futureRef.set(future)
            noteOffTasks[key] = future
        }
    }

    override fun triggerChromatic(note: Int, velocity: Int) {
        sendNoteWithAutoOff(15, note.coerceIn(24, 96), velocity.coerceIn(1, 127))
    }

    override fun triggerPad(padIndex: Int, bankIndex: Int, velocity: Int, presentationNs: Long) {
        val channel = bankIndex.coerceIn(0, 9)
        val note = 36 + padIndex.coerceIn(0, 15)
        val strength = velocity.coerceIn(1, 127)
        synchronized(deviceLock) {
            if (closed) return
            if (selectedPort == null) ensureConnected()
            if (selectedPort == null) return
            val delayNs = presentationNs - System.nanoTime()
            if (presentationNs <= 0L || delayNs !in 1L..100_000_000L) {
                sendNoteWithAutoOff(channel, note, strength)
            } else {
                val generation = transportGeneration
                clockExecutor.schedule({
                    synchronized(deviceLock) {
                        if (!closed && generation == transportGeneration) sendNoteWithAutoOff(channel, note, strength)
                    }
                }, delayNs, TimeUnit.NANOSECONDS)
            }
        }
    }

    private fun sendRealtimeStatus(status: Int) {
        sendShortMessage(ShortMessage(status))
    }

    private fun scheduleClockTicks(bpm: Int) {
        if (closed) return
        clockTask.getAndSet(null)?.cancel(false)
        val safeBpm = GrooveTempo.clamp(bpm)
        clockBpm = safeBpm
        val periodNs = (60_000_000_000L / (safeBpm * 24L)).coerceAtLeast(1_000_000L)
        val future = runCatching {
            clockExecutor.scheduleAtFixedRate(
                { synchronized(deviceLock) {
                    if (clockRunning && !closed) sendRealtimeStatus(ShortMessage.TIMING_CLOCK)
                } },
                0L,
                periodNs,
                TimeUnit.NANOSECONDS
            )
        }.getOrNull()
        clockTask.set(future)
    }

    override fun startMidiClock(bpm: Int): Unit = synchronized(deviceLock) {
        if (closed) return@synchronized
        if (selectedPort == null) ensureConnected()
        if (!clockRunning) sendRealtimeStatus(ShortMessage.START)
        clockRunning = true
        scheduleClockTicks(bpm)
    }

    override fun updateMidiClockBpm(bpm: Int): Unit = synchronized(deviceLock) {
        if (closed) return@synchronized
        clockBpm = GrooveTempo.clamp(bpm)
        if (clockRunning) scheduleClockTicks(clockBpm)
    }

    override fun stopMidiClock(): Unit = synchronized(deviceLock) {
        clockTask.getAndSet(null)?.cancel(false)
        drainLocked()
        clockRunning = false
    }

    override fun close() {
        synchronized(deviceLock) {
            if (closed) return
            disconnect()
            closed = true
        }
        clockExecutor.shutdownNow()
    }
}

class JvmTrXsMidiBackend : TrXsMidiBackend {
    override fun listMidiDevices(): List<TrXsMidiDevice> = emptyList()

    override fun uploadKitToHardware(
        device: TrXsMidiDevice, sourceKit: KitData, targetSlot: Int, restartAfter: String?,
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
