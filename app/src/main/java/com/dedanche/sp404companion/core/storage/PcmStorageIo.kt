package com.dedanche.sp404companion.core.storage

import java.io.File
import com.dedanche.sp404companion.core.audio.OfflineFloatAdmission
import com.dedanche.sp404companion.core.audio.RenderCancellation
import java.io.FileOutputStream
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.channels.FileChannel
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.nio.file.StandardOpenOption

internal object PcmStorageIo {
    @Volatile
    internal var writeAtomicPublishHookForTesting: ((File, File) -> Unit)? = null

    private fun parentDirOf(file: File): File =
        checkNotNull(file.absoluteFile.parentFile) { "Missing parent directory for ${file.path}" }

    fun writeAtomicBytes(file: File, bytes: ByteArray, publish: (File, File) -> Unit = ::replaceFile) {
        val dir = parentDirOf(file)
        val tmp = Files.createTempFile(dir.toPath(), ".${file.name}.", ".tmp").toFile()
        try {
            FileOutputStream(tmp).use { fos ->
                fos.write(bytes)
                fos.flush()
                fos.fd.sync()
            }
            val hook = writeAtomicPublishHookForTesting
            if (hook != null) hook(tmp, file) else publish(tmp, file)
        } catch (t: Throwable) {
            if (tmp.isFile) tmp.delete()
            throw t
        }
    }

    private fun replaceFile(tmp: File, file: File) {
        try {
            Files.move(tmp.toPath(), file.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
        } catch (_: AtomicMoveNotSupportedException) {
            Files.move(tmp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING)
        }
    }

    private fun replacePcmAtomically(tmp: File, file: File) {
        Files.move(tmp.toPath(), file.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
    }

    @Synchronized
    internal fun publishPcm(tmp: File, file: File, replace: (File, File) -> Unit = ::replacePcmAtomically) {
        recoverPcm(file)
        val dir = parentDirOf(file)
        val sidecar = floatFile(file)
        val backup = if (sidecar.exists()) {
            val staged = File(dir, ".${sidecar.name}.${tmp.name}.rollback")
            check(!staged.exists())
            try { replacePcmAtomically(sidecar, staged) } catch (t: Throwable) { staged.delete(); throw t }
            staged
        } else null
        // Persist sidecar invalidation before publishing a different PCM.
        try {
            if (backup != null) syncDirectory(dir)
            replace(tmp, file)
        } catch (t: Throwable) {
            if (backup != null) {
                try { replacePcmAtomically(backup, sidecar); syncDirectory(dir) } catch (restore: Throwable) { t.addSuppressed(restore) }
            }
            throw t
        }
        syncDirectory(dir)
        if (backup != null) {
            Files.deleteIfExists(backup.toPath())
            syncDirectory(dir)
        }
    }

    // A surviving staged PCM means the atomic rename did not commit.
    // Never recover legacy rollback names or ambiguous multiple transactions.
    @Synchronized
    private fun recoverPcm(pcm: File) {
        val dir = parentDirOf(pcm)
        val sidecar = floatFile(pcm)
        val prefix = ".${sidecar.name}."
        val candidates = dir.listFiles { f ->
            f.name.startsWith(prefix) && f.name.endsWith(".rollback")
        }.orEmpty()
        if (candidates.isEmpty()) return
        val backup = candidates.singleOrNull()
        val staged = backup?.name?.removePrefix(prefix)?.removeSuffix(".rollback")
        if (backup != null && staged != null && staged.startsWith(".${pcm.name}.") &&
            staged.endsWith(".tmp") && File(dir, staged).isFile &&
            !sidecar.exists() && pcm.isFile && backup.length() == pcm.length() * 2L) {
            replacePcmAtomically(backup, sidecar)
            syncDirectory(dir)
            Files.deleteIfExists(File(dir, staged).toPath())
        }
        // Unknown/committed backups cannot safely be attached to current PCM.
        candidates.forEach { Files.deleteIfExists(it.toPath()) }
        syncDirectory(dir)
    }

    fun syncDirectory(directory: File) {
        try {
            FileChannel.open(directory.toPath(), StandardOpenOption.READ).use { it.force(true) }
        } catch (e: java.nio.file.AccessDeniedException) {
            // Windows NTFS rejects FileChannel.open(READ) on directories in JVM host unit tests;
            // Android/Linux POSIX filesystems still execute force(true) without falling back.
            if (!System.getProperty("os.name").orEmpty().startsWith("Windows", ignoreCase = true)) {
                throw e
            }
        }
    }

    fun writeAtomicText(file: File, text: String) {
        writeAtomicBytes(file, text.toByteArray(Charsets.UTF_8))
    }

    @Synchronized
    fun writeShortArrayLE(file: File, pcm: ShortArray) {
        require(pcm.size <= 4 * 1024 * 1024) { "PCM exceeds storage limit" }
        val buf = ByteBuffer.wrap(OfflineFloatAdmission.bytes(pcm.size * 2)).order(ByteOrder.LITTLE_ENDIAN)
        for (i in pcm.indices) { RenderCancellation.checkpoint(i); buf.putShort(pcm[i]) }
        // Only invalidate after the replacement has been fully staged and synced.
        writeAtomicBytes(file, buf.array()) { tmp, target -> publishPcm(tmp, target) }
    }

    @Synchronized
    fun readShortArrayLE(file: File): ShortArray? {
        if (!file.exists()) return null
        val bytes = file.inputStream().use { readBoundedBytes(it, 8 * 1024 * 1024) } ?: return null
        if (bytes.size % 2 != 0) return null
        val out = OfflineFloatAdmission.shorts(bytes.size / 2)
        val buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        for (i in out.indices) { RenderCancellation.checkpoint(i); out[i] = buf.short }
        return out
    }

    fun floatFile(pcm: File): File = File(parentDirOf(pcm), "${pcm.nameWithoutExtension}.f32")

    @Synchronized
    fun writeFloatAudio(pcm: File, samples: FloatArray) {
        recoverPcm(pcm)
        val maxFloats = if (pcm.name.endsWith("_stereo.pcm")) 4 * 1024 * 1024 else 2 * 1024 * 1024
        require(samples.size <= maxFloats && pcm.length() == samples.size * 2L)
        require(samples.all { it.isFinite() && it in -1f..1f })
        val buf = ByteBuffer.wrap(OfflineFloatAdmission.bytes(samples.size * 4)).order(ByteOrder.LITTLE_ENDIAN)
        samples.forEachIndexed { i, value -> RenderCancellation.checkpoint(i); buf.putFloat(value) }
        writeAtomicBytes(floatFile(pcm), buf.array())
    }

    @Synchronized
    fun readFloatAudio(pcm: File): FloatArray? {
        recoverPcm(pcm)
        val file = floatFile(pcm)
        if (!file.exists()) return null
        val maxBytes = if (pcm.name.endsWith("_stereo.pcm")) 16 * 1024 * 1024 else 8 * 1024 * 1024
        check(pcm.isFile && pcm.length() % 2L == 0L && file.length() == pcm.length() * 2L && file.length() <= maxBytes.toLong())
        val bytes = checkNotNull(file.inputStream().use { readBoundedBytes(it, maxBytes) })
        check(bytes.size.toLong() == pcm.length() * 2L && bytes.size % 4 == 0)
        val buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        return OfflineFloatAdmission.floats(buf.remaining() / 4) { buf.float.also { check(it.isFinite() && it in -1f..1f) } }
    }

    fun stereoFile(mono: File): File = File(parentDirOf(mono), "${mono.nameWithoutExtension}_stereo.pcm")

    @Synchronized
    fun readStereo(mono: File, frames: Int): ShortArray? {
        val file = stereoFile(mono)
        if (!file.exists()) return null
        check(frames >= 0 && file.length() == frames * 4L) { "Invalid stereo length in ${file.name}" }
        return checkNotNull(readShortArrayLE(file)).also { check(it.size.toLong() == frames * 2L) }
    }

    fun readBoundedBytes(input: InputStream, maxBytes: Int): ByteArray? {
        require(maxBytes >= 0)
        val buffer = OfflineFloatAdmission.bytes(8192)
        val out = com.dedanche.sp404companion.core.audio.TrackedByteOutput(maxBytes)
        var total = 0
        while (true) {
            RenderCancellation.checkpoint(0)
            val read = input.read(buffer)
            if (read < 0) break
            if (read == 0) {
                val byte = input.read()
                if (byte < 0) break
                if (total == maxBytes) return null
                out.write(byte)
                total++
                continue
            }
            if (read > maxBytes - total) return null
            total += read
            out.write(buffer, 0, read)
        }
        return out.toByteArray()
    }
}
