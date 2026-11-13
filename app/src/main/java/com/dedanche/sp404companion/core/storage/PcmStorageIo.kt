package com.dedanche.sp404companion.core.storage

import java.io.File
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

internal object PcmStorageIo {
    fun writeShortArrayLE(file: File, pcm: ShortArray) {
        val buf = ByteBuffer.allocate(pcm.size * 2).order(ByteOrder.LITTLE_ENDIAN)
        for (s in pcm) buf.putShort(s)
        file.writeBytes(buf.array())
    }

    fun readShortArrayLE(file: File): ShortArray? {
        if (!file.exists()) return null
        val bytes = file.readBytes()
        if (bytes.isEmpty() || bytes.size % 2 != 0) return null
        val out = ShortArray(bytes.size / 2)
        val buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        for (i in out.indices) out[i] = buf.short
        return out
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
