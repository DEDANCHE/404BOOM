package com.dedanche.sp404companion.core.audio

import java.io.OutputStream

/** Bounded offline byte accumulator; backing arrays and final copy are budgeted. */
internal class TrackedByteOutput(private val limit: Int) : OutputStream() {
    init { require(limit >= 0) }
    private var data = OfflineFloatAdmission.bytes(minOf(limit, 8192))
    private var count = 0
    private fun reserve(extra: Int) {
        require(extra >= 0 && extra <= limit - count) { "Byte output limit exceeded" }
        RenderCancellation.checkpoint(0)
        val needed = count + extra
        if (needed <= data.size) return
        val next = maxOf(needed.toLong(), data.size.toLong() * 2).coerceAtMost(limit.toLong()).toInt()
        val replacement = OfflineFloatAdmission.bytes(next)
        data.copyInto(replacement, endIndex = count)
        data = replacement
    }
    override fun write(b: Int) {
        reserve(1)
        data[count++] = b.toByte()
    }
    override fun write(b: ByteArray, off: Int, len: Int) {
        require(off >= 0 && len >= 0 && off <= b.size - len)
        reserve(len)
        b.copyInto(data, count, off, off + len)
        count += len
    }
    fun toByteArray(): ByteArray {
        RenderCancellation.checkpoint(0)
        return OfflineFloatAdmission.bytes(count).also { data.copyInto(it, endIndex = count) }
    }
}
