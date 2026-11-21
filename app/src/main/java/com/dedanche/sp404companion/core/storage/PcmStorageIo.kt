package com.dedanche.sp404companion.core.storage

import java.io.File
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

internal object PcmStorageIo {
    fun writeShortArrayLE(file: File, pcm: ShortArray) {
        val buf = ByteBuffer.allocate(pcm.size * 2).order(ByteOrder.LITTLE_ENDIAN)
        for (s in pcm) buf.putShort(s)
        val tmp = File(file.parentFile, "${file.name}.tmp")
        tmp.writeBytes(buf.array())
        java.nio.file.Files.move(tmp.toPath(), file.toPath(), java.nio.file.StandardCopyOption.ATOMIC_MOVE,
            java.nio.file.StandardCopyOption.REPLACE_EXISTING)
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
        check(file.length() == frames * 4L) { "Invalid stereo length in ${file.name}" }
        return checkNotNull(readShortArrayLE(file))
    }

    fun readBoundedBytes(input: InputStream, maxBytes: Int): ByteArray? {
        val buffer = ByteArray(8192)
        val out = java.io.ByteArrayOutputStream()
        var total = 0
        while (true) {
            val read = input.read(buffer)
            if (read <= 0) break
            total += read
            if (total > maxBytes) return null
            out.write(buffer, 0, read)
        }
        return out.toByteArray()
    }
}
