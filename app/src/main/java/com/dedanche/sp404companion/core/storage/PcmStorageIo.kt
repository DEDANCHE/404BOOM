package com.dedanche.sp404companion.core.storage

import java.io.File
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
    fun writeAtomicBytes(file: File, bytes: ByteArray) {
        val tmp = File.createTempFile("${file.name}.", ".tmp", file.parentFile)
        try {
            FileOutputStream(tmp).use { fos ->
                fos.write(bytes)
                fos.flush()
                fos.fd.sync()
            }
            try {
                Files.move(
                    tmp.toPath(),
                    file.toPath(),
                    StandardCopyOption.ATOMIC_MOVE,
                    StandardCopyOption.REPLACE_EXISTING
                )
            } catch (_: AtomicMoveNotSupportedException) {
                Files.move(tmp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING)
            }
        } catch (t: Throwable) {
            if (tmp.isFile) tmp.delete()
            throw t
        }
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

    fun writeShortArrayLE(file: File, pcm: ShortArray) {
        val buf = ByteBuffer.allocate(pcm.size * 2).order(ByteOrder.LITTLE_ENDIAN)
        for (s in pcm) buf.putShort(s)
        writeAtomicBytes(file, buf.array())
    }

    fun readShortArrayLE(file: File): ShortArray? {
        if (!file.exists()) return null
        val bytes = file.readBytes()
        if (bytes.size % 2 != 0) return null
        val out = ShortArray(bytes.size / 2)
        val buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        for (i in out.indices) out[i] = buf.short
        return out
    }

    fun stereoFile(mono: File): File = File(mono.parentFile, "${mono.nameWithoutExtension}_stereo.pcm")

    fun readStereo(mono: File, frames: Int): ShortArray? {
        val file = stereoFile(mono)
        if (!file.exists()) return null
        check(frames >= 0 && file.length() == frames * 4L) { "Invalid stereo length in ${file.name}" }
        return checkNotNull(readShortArrayLE(file))
    }

    fun readBoundedBytes(input: InputStream, maxBytes: Int): ByteArray? {
        val buffer = ByteArray(8192)
        val out = java.io.ByteArrayOutputStream()
        var total = 0
        while (true) {
            val read = input.read(buffer)
            if (read < 0) break
            if (read == 0) continue
            total += read
            if (total > maxBytes) return null
            out.write(buffer, 0, read)
        }
        return out.toByteArray()
    }
}
