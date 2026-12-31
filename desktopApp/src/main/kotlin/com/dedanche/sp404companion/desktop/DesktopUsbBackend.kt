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
            val previous = (prefs.all()["export_wav_seq"] as? Number)?.toLong() ?: 0L
            check(previous >= 0L) { "Invalid WAV sequence" }
            val last = Math.addExact(previous, count.toLong())
            val start = previous + 1L
            check(prefs.commit(mapOf("export_wav_seq" to last))) { "Failed to persist WAV export sequence" }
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

    private val transfer = DesktopBankTransfer(TransferReceipts(prefs))
    override fun findSp404SamplerDevice(): UsbSamplerDevice? = WindowsSamplerPort.find()
    override fun hasPermission(device: UsbSamplerDevice): Boolean = WindowsSamplerPort.resolve(device) != null

    override suspend fun inspectHardwareBank(
        device: UsbSamplerDevice, projectNum1Based: Int, bankChar: Char
    ): Result<List<Sp404UsbProtocol.ParsedPadBlockMetadata>> = transfer.inspectHardwareBank(device, projectNum1Based, bankChar)

    override suspend fun exportBatchBanks(
        device: UsbSamplerDevice, projectNum1Based: Int, entries: List<BatchBankEntry>,
        mode: UsbExportTarget, busFxMode: BusFxRoutingMode, exportStereo: Boolean,
        batchExportId: String, onSdBankVerified: (Char, String) -> Unit, onProgress: (Int, Int, String) -> Unit
    ): Result<Unit> = transfer.exportBatchBanks(device, projectNum1Based, entries, mode, busFxMode, exportStereo, batchExportId, onSdBankVerified, onProgress)

    override suspend fun exportBank(
        device: UsbSamplerDevice, projectNum1Based: Int, targetBank: Char, pads: List<KitPad>,
        mode: UsbExportTarget, busFxMode: BusFxRoutingMode, is808Kit: Boolean,
        suggestedBpm: Int, genreTag: String,
        exportStereo: Boolean,
        padsOnly: Boolean,
        onSdBankVerified: (Char, String) -> Unit, onProgress: (Int, Int, String) -> Unit
    ): Result<Unit> = transfer.exportBank(device, projectNum1Based, targetBank, pads, mode, busFxMode, is808Kit, suggestedBpm, genreTag, exportStereo, padsOnly, onSdBankVerified, onProgress)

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
        Sp404LocalZipBuilder.validateBank(bankChar, pads)
        check(root.isDirectory || root.mkdirs()) { "Cannot open export folder" }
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
        val activeFormats = WavBitFormat.normalizeExports(formats).ifEmpty { setOf(WavBitFormat.PCM_16BIT) }.toList()
        val multiFmt = activeFormats.size > 1
        val createdSubDirs = linkedSetOf<File>()
        var seq = reserveSeq(pads.count { it.pcm.isNotEmpty() } * activeFormats.size)
        var written = 0
        ensureActive()
        check(stagingDir.mkdir()) { "Cannot create export staging folder" }
        try {
            pads.forEachIndexed { idx, pad ->
                ensureActive()
                if (pad.pcm.isEmpty()) return@forEachIndexed
                val wavs = Sp404LocalZipBuilder.encodePadWavs(pad, pads, activeFormats, exportStereo, shapingConfig, "$bankChar/$genreTag", idx)
                for (fmt in activeFormats) {
                    val outDir = if (multiFmt) File(stagingDir, fmt.folderName).apply { mkdirs(); createdSubDirs.add(this) } else stagingDir
                    val name = Sp404LocalZipBuilder.formatExportWavName(engineTag, pad, idx, seq++)
                    ensureActive()
                    val file = File(outDir, name)
                    val bytes = checkNotNull(wavs[fmt])
                    writeFileSynced(file, bytes)
                    check(file.length() == bytes.size.toLong()) { "Incomplete WAV export: $name" }
                    written++
                }
            }
            writeFileSynced(
                File(stagingDir, "README.txt"),
                Sp404LocalZipBuilder.buildKitReadme(bankChar, genreTag, suggestedBpm, pads, activeFormats, exportStereo).toByteArray(Charsets.UTF_8)
            )
            for (subDir in createdSubDirs) PcmStorageIo.syncDirectory(subDir)
            PcmStorageIo.syncDirectory(stagingDir)
            ensureActive()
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
        require(entries.isNotEmpty()) { "Batch queue is empty" }
        require(entries.map { it.bankChar }.distinct().size == entries.size) { "Duplicate bank in batch" }
        for (entry in entries) {
            Sp404LocalZipBuilder.validateBank(entry.bankChar, entry.pads)
        }
        val safeRegex = Regex("[^A-Za-z0-9_-]")
        val prjPrefix = "PRJ%02d".format(java.util.Locale.ROOT, projectNum1Based)
        var total = 0
        for (entry in entries) {
            val cleanGenre = com.dedanche.sp404companion.core.storage.PresetVaultFilter.stripDiacritics(entry.genreLabel)
                .replace(safeRegex, "").take(12).ifEmpty { "KIT" }
            val cleanEngine = com.dedanche.sp404companion.core.storage.PresetVaultFilter.stripDiacritics(entry.engineTag)
                .replace(safeRegex, "").take(8).ifEmpty { "KIT" }
            val cleanSeed = entry.seedHex.replace(safeRegex, "").take(12).ifEmpty { "0000" }
            val folderName = "${prjPrefix}_BANK_${entry.bankChar}_${cleanEngine}_${cleanGenre}_${cleanSeed}"
            total += exportUnzippedToFolder(
                folder, folderName,
                entry.bankChar, "${entry.engineTag}_${entry.genreLabel}", entry.suggestedBpm, entry.pads,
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
            val children = dir.listFiles() ?: if (depth == 0) error("Cannot read selected folder") else return
            for (file in children) {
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

