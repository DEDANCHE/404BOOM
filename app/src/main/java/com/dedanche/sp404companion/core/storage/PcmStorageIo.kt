package com.dedanche.sp404companion.core.storage

import com.dedanche.sp404companion.core.audio.OfflineFloatAdmission
import com.dedanche.sp404companion.core.audio.RenderCancellation
import java.io.DataInputStream
import java.io.EOFException
import java.io.File
import java.io.FileInputStream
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
    private const val SAMPLE_BLOCK_BYTES = 16 * 1024
    private const val MAX_PCM_SAMPLES = 4 * 1024 * 1024

    @Volatile
    internal var writeAtomicPublishHookForTesting: ((File, File) -> Unit)? = null

    private fun parentDirOf(file: File): File =
        checkNotNull(file.absoluteFile.parentFile) { "Missing parent directory for ${file.path}" }

    fun writeAtomicBytes(file: File, bytes: ByteArray, publish: (File, File) -> Unit = ::replaceFile) =
        writeAtomic(file, publish) { it.write(bytes) }

    private fun writeAtomic(file: File, publish: (File, File) -> Unit, write: (FileOutputStream) -> Unit) {
        val dir = parentDirOf(file)
        val tmp = Files.createTempFile(dir.toPath(), ".${file.name}.", ".tmp").toFile()
        try {
            FileOutputStream(tmp).use { fos ->
                write(fos)
                fos.flush()
                fos.fd.sync()
            }
            val hook = writeAtomicPublishHookForTesting
            if (hook != null) hook(tmp, file) else publish(tmp, file)
        } catch (t: Throwable) {
            val rollbackMarker = File(dir, ".${floatFile(file).name}.${tmp.name}.rollback")
            if (tmp.isFile && !rollbackMarker.isFile) tmp.delete()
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
        // Only invalidate after the replacement has been fully staged and synced.
        writePcm(file, pcm) { tmp, target -> publishPcm(tmp, target) }
    }

    /** A session generation uses unique files and syncs the directory before publishing its manifest. */
    @Synchronized
    fun writeNewSessionPcm(file: File, pcm: ShortArray) {
        check(!file.exists() && !floatFile(file).exists()) { "Session audio already exists" }
        writePcm(file, pcm, ::replacePcmAtomically)
    }

    private fun writePcm(file: File, pcm: ShortArray, publish: (File, File) -> Unit) {
        require(pcm.size <= MAX_PCM_SAMPLES) { "PCM exceeds storage limit" }
        writeSampleBlocks(file, pcm.size, Short.SIZE_BYTES, publish) { buffer, offset, count ->
            buffer.asShortBuffer().put(pcm, offset, count)
        }
    }

    @Synchronized
    fun readShortArrayLE(file: File): ShortArray? {
        if (!file.exists()) return null
        return FileInputStream(file).use { input ->
            val bytes = input.channel.size()
            if (bytes < 0 || bytes > MAX_PCM_SAMPLES.toLong() * Short.SIZE_BYTES || bytes % Short.SIZE_BYTES != 0L) return null
            val out = OfflineFloatAdmission.shorts((bytes / Short.SIZE_BYTES).toInt())
            val complete = readSampleBlocks(input, out.size, Short.SIZE_BYTES) { buffer, offset, count ->
                buffer.asShortBuffer().get(out, offset, count)
            }
            out.takeIf { complete }
        }
    }

    fun floatFile(pcm: File): File = File(parentDirOf(pcm), "${pcm.nameWithoutExtension}.f32")

    @Synchronized
    fun writeFloatAudio(pcm: File, samples: FloatArray) {
        recoverPcm(pcm)
        writeFloats(pcm, samples)
    }

    @Synchronized
    fun writeNewSessionFloat(pcm: File, samples: FloatArray) {
        check(!floatFile(pcm).exists()) { "Session float audio already exists" }
        writeFloats(pcm, samples)
    }

    private fun writeFloats(pcm: File, samples: FloatArray) {
        val maxFloats = if (pcm.name.endsWith("_stereo.pcm")) 4 * 1024 * 1024 else 2 * 1024 * 1024
        require(samples.size <= maxFloats && pcm.length() == samples.size * 2L)
        require(samples.all { it.isFinite() && it in -1f..1f })
        writeSampleBlocks(floatFile(pcm), samples.size, Float.SIZE_BYTES, ::replaceFile) { buffer, offset, count ->
            buffer.asFloatBuffer().put(samples, offset, count)
        }
    }

    @Synchronized
    fun readFloatAudio(pcm: File): FloatArray? {
        recoverPcm(pcm)
        return readFloats(pcm)
    }

    /** Versioned session PCM is never replaced in place and has no sidecar rollback. */
    @Synchronized
    fun readSessionFloat(pcm: File): FloatArray? = readFloats(pcm)

    private fun readFloats(pcm: File): FloatArray? {
        val file = floatFile(pcm)
        if (!file.exists()) return null
        val maxBytes = if (pcm.name.endsWith("_stereo.pcm")) 16 * 1024 * 1024 else 8 * 1024 * 1024
        val pcmBytes = pcm.length()
        check(pcm.isFile && pcmBytes % Short.SIZE_BYTES == 0L && pcmBytes <= maxBytes / 2L)
        return FileInputStream(file).use { input ->
            val bytes = input.channel.size()
            check(bytes == pcmBytes * 2 && bytes % Float.SIZE_BYTES == 0L)
            val out = OfflineFloatAdmission.floats((bytes / Float.SIZE_BYTES).toInt())
            check(readSampleBlocks(input, out.size, Float.SIZE_BYTES) { buffer, offset, count ->
                buffer.asFloatBuffer().get(out, offset, count)
                for (i in offset until offset + count) check(out[i].isFinite() && out[i] in -1f..1f)
            })
            out
        }
    }

    private fun writeSampleBlocks(
        file: File, sampleCount: Int, sampleBytes: Int, publish: (File, File) -> Unit,
        fill: (ByteBuffer, Int, Int) -> Unit
    ) {
        writeAtomic(file, publish) { output ->
            val buffer = sampleBuffer(sampleCount, sampleBytes)
            val blockSamples = SAMPLE_BLOCK_BYTES / sampleBytes
            for (offset in 0 until sampleCount step blockSamples) {
                RenderCancellation.checkpoint(offset)
                val count = minOf(blockSamples, sampleCount - offset)
                fill(buffer, offset, count)
                output.write(buffer.array(), 0, count * sampleBytes)
            }
        }
    }

    private fun readSampleBlocks(
        input: FileInputStream, sampleCount: Int, sampleBytes: Int,
        decode: (ByteBuffer, Int, Int) -> Unit
    ): Boolean {
        val buffer = sampleBuffer(sampleCount, sampleBytes)
        val data = DataInputStream(input)
        val blockSamples = SAMPLE_BLOCK_BYTES / sampleBytes
        for (offset in 0 until sampleCount step blockSamples) {
            RenderCancellation.checkpoint(offset)
            val count = minOf(blockSamples, sampleCount - offset)
            try {
                data.readFully(buffer.array(), 0, count * sampleBytes)
            } catch (_: EOFException) {
                return false
            }
            decode(buffer, offset, count)
        }
        return data.read() == -1
    }

    private fun sampleBuffer(sampleCount: Int, sampleBytes: Int): ByteBuffer =
        ByteBuffer.wrap(OfflineFloatAdmission.bytes(minOf(SAMPLE_BLOCK_BYTES, sampleCount * sampleBytes)))
            .order(ByteOrder.LITTLE_ENDIAN)

    fun stereoFile(mono: File): File = File(parentDirOf(mono), "${mono.nameWithoutExtension}_stereo.pcm")

    @Synchronized
    fun readStereo(mono: File, frames: Int): ShortArray? {
        val file = stereoFile(mono)
        if (!file.exists()) return null
        check(frames >= 0 && file.length() == frames * 4L) { "Invalid stereo length in ${file.name}" }
        return checkNotNull(readShortArrayLE(file)).also { check(it.size.toLong() == frames * 2L) }
    }

    /** Streams validation of a Float32 sidecar using a small buffer without allocating a full FloatArray. */
    fun validateFloatAudioStreaming(pcm: File): Boolean {
        val file = floatFile(pcm)
        if (!file.exists()) return false
        val maxBytes = if (pcm.name.endsWith("_stereo.pcm")) 16 * 1024 * 1024 else 8 * 1024 * 1024
        val pcmBytes = pcm.length()
        check(pcm.isFile && pcmBytes % Short.SIZE_BYTES == 0L && pcmBytes <= maxBytes / 2L)
        FileInputStream(file).use { input ->
            val bytes = input.channel.size()
            check(bytes == pcmBytes * 2L && bytes % Float.SIZE_BYTES == 0L)
            val buf = ByteArray(16 * 1024)
            val bb = ByteBuffer.wrap(buf).order(ByteOrder.LITTLE_ENDIAN)
            var remaining = bytes
            while (remaining > 0L) {
                RenderCancellation.checkpoint(0)
                val want = minOf(buf.size.toLong(), remaining).toInt()
                var filled = 0
                while (filled < want) {
                    val r = input.read(buf, filled, want - filled)
                    check(r > 0) { "Unexpected EOF in ${file.name}" }
                    filled += r
                }
                bb.clear()
                bb.limit(filled)
                val floats = filled / Float.SIZE_BYTES
                for (i in 0 until floats) {
                    val v = bb.getFloat(i * Float.SIZE_BYTES)
                    check(v.isFinite() && v in -1f..1f) { "Non-finite or out-of-range float in ${file.name}" }
                }
                remaining -= filled
            }
        }
        return true
    }

    /** Streams bounded bytes directly from [input] into [destination] with fsync; returns byte count or null if over [maxBytes]. */
    fun copyBoundedToFile(input: InputStream, destination: File, maxBytes: Int): Int? {
        require(maxBytes >= 0)
        val buffer = ByteArray(16 * 1024)
        var total = 0
        try {
            FileOutputStream(destination).use { fos ->
                while (true) {
                    RenderCancellation.checkpoint(0)
                    val read = input.read(buffer)
                    if (read < 0) break
                    if (read == 0) continue
                    if (read > maxBytes - total) {
                        runCatching { fos.close() }
                        destination.delete()
                        return null
                    }
                    fos.write(buffer, 0, read)
                    total += read
                }
                fos.flush()
                fos.fd.sync()
            }
            return total
        } catch (t: Throwable) {
            destination.delete()
            throw t
        }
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
