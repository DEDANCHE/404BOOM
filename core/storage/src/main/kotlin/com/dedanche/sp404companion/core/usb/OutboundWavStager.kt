package com.dedanche.sp404companion.core.usb

import com.dedanche.sp404companion.core.audio.KitPad
import com.dedanche.sp404companion.core.storage.moveReplacing
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream
import java.nio.ByteBuffer
import java.security.MessageDigest
import java.util.Locale

/**
 * Pure-JVM temp WAV / kit ZIP stager for desktop outbound drag-and-drop (DAWs / Explorer).
 */
object OutboundWavStager {
    private const val STAGING_FOLDER = "drag_wav"
    private const val KIT_STAGING_FOLDER = "drag_kits"
    private const val MAX_BUCKETS = 24
    private const val MAX_KIT_ENTRIES = 12
    private const val SAMPLE_RATE = 48000
    private val UNSAFE_NAME_CHARS = Regex("[^A-Z0-9_-]+")
    private val UNSAFE_FILE_CHARS = Regex("[^A-Za-z0-9._-]+")

    fun stagePadWav(
        cacheDir: File,
        pad: KitPad,
        padIndex: Int,
        exportStereo: Boolean
    ): String? {
        if (pad.pcm.isEmpty()) return null
        val (samples, channels) = resolveValidatedPcm(pad, exportStereo)

        val safeName = pad.name
            .uppercase(Locale.ROOT)
            .replace(UNSAFE_NAME_CHARS, "_")
            .trim('_')
            .ifBlank { "PAD_%02d".format(Locale.ROOT, (padIndex.coerceIn(0, 15)) + 1) }
            .take(40)
        val fileName = "%02d_%s.wav".format(Locale.ROOT, (padIndex.coerceIn(0, 15)) + 1, safeName)

        val expectedSize = 44L + samples.size.toLong() * 2L
        val bucketKey = hashKey(padIndex, safeName, channels, samples)
        val rootDir = File(cacheDir, STAGING_FOLDER)
        val bucketDir = File(rootDir, bucketKey)
        val outFile = File(bucketDir, fileName)

        if (outFile.isFile && outFile.length() == expectedSize) {
            return outFile.absolutePath
        }

        val wavBytes = Sp404UsbProtocol.pcmToStandardWav(samples, SAMPLE_RATE, channels)
        if (!bucketDir.exists() && !bucketDir.mkdirs()) return null
        writeBytesAtomic(bucketDir, outFile, wavBytes)
        pruneOldBuckets(rootDir, activeBucketName = bucketKey)
        return outFile.absolutePath
    }

    internal fun hashKey(padIndex: Int, safeName: String, channels: Int, samples: ShortArray): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val header = ByteBuffer.allocate(12)
            .putInt(padIndex)
            .putInt(channels)
            .putInt(samples.size)
            .array()
        digest.update(header)
        digest.update(safeName.toByteArray(Charsets.UTF_8))
        hashSampleFingerprint(digest, samples)
        val bytes = digest.digest()
        return buildString(12) {
            for (i in 0 until 6) {
                append("%02x".format(Locale.ROOT, bytes[i].toInt() and 0xFF))
            }
        }
    }

    fun hashKitKey(pads: List<KitPad>, exportStereo: Boolean, extraTag: String = ""): String {
        val digest = MessageDigest.getInstance("SHA-256")
        digest.update(if (exportStereo) 2 else 1)
        if (extraTag.isNotEmpty()) digest.update(extraTag.toByteArray(Charsets.UTF_8))
        val hdr = ByteBuffer.allocate(8)
        pads.forEachIndexed { idx, pad ->
            hdr.putInt(0, idx)
            hdr.putInt(4, pad.pcm.size)
            digest.update(hdr.array())
            digest.update(pad.name.toByteArray(Charsets.UTF_8))
            if (pad.pcm.isNotEmpty()) {
                val (samples, ch) = resolveValidatedPcm(pad, exportStereo)
                digest.update(ch.toByte())
                hashSampleFingerprint(digest, samples)
            }
        }
        val bytes = digest.digest()
        return buildString(8) {
            for (i in 0 until 4) {
                append("%02x".format(Locale.ROOT, bytes[i].toInt() and 0xFF))
            }
        }
    }

    fun stageKitZip(
        cacheDir: File,
        zipFileName: String,
        contentHash: String? = null,
        writeZip: (OutputStream) -> Unit
    ): String? {
        val raw = zipFileName.replace(UNSAFE_FILE_CHARS, "_").trim('_').ifBlank { "404BOOM_KIT.zip" }
        val baseWithoutExt = if (raw.lowercase(Locale.ROOT).endsWith(".zip")) raw.dropLast(4) else raw
        val safeHash = contentHash?.replace(UNSAFE_NAME_CHARS, "")?.take(12)?.takeIf { it.isNotEmpty() }
        val safeName = if (safeHash != null) "${baseWithoutExt}_$safeHash.zip" else "$baseWithoutExt.zip"
        val rootDir = File(cacheDir, KIT_STAGING_FOLDER)
        if (!rootDir.exists() && !rootDir.mkdirs()) return null
        val outFile = File(rootDir, safeName)
        if (safeHash != null && outFile.isFile && outFile.length() > 0L) {
            return outFile.absolutePath
        }
        val tmpFile = File.createTempFile("stager_zip_", ".tmp", rootDir)
        return try {
            FileOutputStream(tmpFile).use { fos -> writeZip(fos) }
            moveReplacing(tmpFile, outFile, replaceExisting = true)
            pruneOldKitEntries(rootDir, activeName = outFile.name)
            outFile.absolutePath
        } catch (_: Throwable) {
            runCatching { tmpFile.delete() }
            null
        }
    }

    fun stageKitWavFiles(
        cacheDir: File,
        folderName: String,
        pads: List<KitPad>,
        exportStereo: Boolean
    ): List<String> {
        val nonEmpty = pads.any { it.pcm.isNotEmpty() }
        if (!nonEmpty) return emptyList()
        val safeFolder = folderName.uppercase(Locale.ROOT).replace(UNSAFE_NAME_CHARS, "_").trim('_')
            .take(40).ifBlank { "404BOOM_KIT" }
        val kitHash = hashKitKey(pads, exportStereo)
        val rootDir = File(cacheDir, KIT_STAGING_FOLDER)
        val kitDirName = "${safeFolder}_$kitHash"
        val kitDir = File(rootDir, kitDirName)
        if (!kitDir.exists() && !kitDir.mkdirs()) return emptyList()
        val paths = mutableListOf<String>()
        pads.forEachIndexed { idx, pad ->
            if (pad.pcm.isEmpty()) return@forEachIndexed
            val (samples, channels) = resolveValidatedPcm(pad, exportStereo)
            val safePadName = pad.name
                .uppercase(Locale.ROOT)
                .replace(UNSAFE_NAME_CHARS, "_")
                .trim('_')
                .ifBlank { "PAD_%02d".format(Locale.ROOT, idx + 1) }
                .take(36)
            val fileName = "%02d_%s.wav".format(Locale.ROOT, idx + 1, safePadName)
            val outFile = File(kitDir, fileName)
            val expectedSize = 44L + samples.size.toLong() * 2L
            if (!outFile.isFile || outFile.length() != expectedSize) {
                val wavBytes = Sp404UsbProtocol.pcmToStandardWav(samples, SAMPLE_RATE, channels)
                writeBytesAtomic(kitDir, outFile, wavBytes)
            }
            paths += outFile.absolutePath
        }
        if (paths.isEmpty()) {
            runCatching { kitDir.deleteRecursively() }
            return emptyList()
        }
        pruneOldKitEntries(rootDir, activeName = kitDir.name)
        return paths
    }

    private fun resolveValidatedPcm(pad: KitPad, exportStereo: Boolean): Pair<ShortArray, Int> {
        if (!exportStereo) return pad.pcm to 1
        val stereo = pad.stereoPcm
        if (stereo != null && stereo.size == pad.pcm.size * 2) return stereo to 2
        val upmixed = ShortArray(pad.pcm.size * 2)
        for (i in pad.pcm.indices) {
            val s = pad.pcm[i]
            upmixed[i * 2] = s
            upmixed[i * 2 + 1] = s
        }
        return upmixed to 2
    }

    private fun hashSampleFingerprint(digest: MessageDigest, samples: ShortArray) {
        val buf = ByteBuffer.allocate(2)
        if (samples.size <= 4096) {
            for (s in samples) {
                buf.putShort(0, s)
                digest.update(buf.array())
            }
        } else {
            val step = (samples.size / 1024).coerceAtLeast(1)
            var i = 0
            while (i < samples.size) {
                buf.putShort(0, samples[i])
                digest.update(buf.array())
                i += step
            }
            buf.putShort(0, samples[samples.size - 1])
            digest.update(buf.array())
        }
    }

    private fun writeBytesAtomic(dir: File, outFile: File, bytes: ByteArray) {
        val tmpFile = File.createTempFile("stager_wav_", ".tmp", dir)
        try {
            tmpFile.writeBytes(bytes)
            moveReplacing(tmpFile, outFile, replaceExisting = true)
        } catch (t: Throwable) {
            runCatching { tmpFile.delete() }
            throw t
        }
    }

    private fun pruneOldKitEntries(rootDir: File, activeName: String) {
        val entries = rootDir.listFiles { file -> file.name != activeName && !file.name.endsWith(".tmp") } ?: return
        val totalWithActive = entries.size + 1
        if (totalWithActive <= MAX_KIT_ENTRIES) return
        val toRemove = totalWithActive - MAX_KIT_ENTRIES
        entries.sortedBy { it.lastModified() }
            .take(toRemove)
            .forEach { entry ->
                runCatching {
                    if (entry.isDirectory) entry.deleteRecursively() else entry.delete()
                }
            }
    }

    private fun pruneOldBuckets(rootDir: File, activeBucketName: String) {
        val dirs = rootDir.listFiles { file -> file.isDirectory && file.name != activeBucketName } ?: return
        val totalWithActive = dirs.size + 1
        if (totalWithActive <= MAX_BUCKETS) return
        val toRemove = totalWithActive - MAX_BUCKETS
        dirs.sortedBy { it.lastModified() }
            .take(toRemove)
            .forEach { runCatching { it.deleteRecursively() } }
    }
}
