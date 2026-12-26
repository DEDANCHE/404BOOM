package com.dedanche.sp404companion.ui.screens

import androidx.compose.ui.graphics.Color
import com.dedanche.sp404companion.core.audio.*
import java.io.*
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.zip.CRC32
import kotlin.math.*

internal data class SlicerProject(
    val edit: SlicerSession.Edit, val bpm: Int, val triplet: Boolean, val group: Int,
    val color: MasterColorMode, val snap: Boolean, val sensitivity: Int, val sync: Boolean
) {
    fun save(file: File) {
        file.parentFile?.mkdirs()
        val tmp = File.createTempFile("mix", ".tmp", file.parentFile)
        try {
            FileOutputStream(tmp).use { fos ->
                DataOutputStream(fos.buffered()).use { out ->
                    out.writeUTF("404MIX1")
                    out.writeInt(edit.marks.size)
                    edit.marks.forEach(out::writeInt)
                    out.writeInt(edit.selected)
                    edit.order.forEach(out::writeInt)
                    edit.mixes.forEachIndexed { i, m ->
                        out.writeBoolean(i in edit.reversedPads)
                        listOf(m.pitch, m.gain, m.pan, m.attack, m.release).forEach(out::writeInt)
                        out.writeBoolean(m.normalize)
                        out.writeUTF(m.mode)
                    }
                    out.writeInt(bpm)
                    out.writeBoolean(triplet)
                    out.writeInt(group)
                    out.writeUTF(color.name)
                    out.writeBoolean(snap)
                    out.writeInt(sensitivity)
                    out.writeBoolean(sync)
                    out.flush()
                    fos.fd.sync()
                }
            }
            try {
                Files.move(tmp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
            } catch (_: java.nio.file.AtomicMoveNotSupportedException) {
                Files.move(tmp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING)
            }
        } finally { tmp.delete() }
    }

    companion object {
        fun load(file: File, frames: Int) = DataInputStream(file.inputStream().buffered()).use { input ->
            fun number(range: IntRange) = input.readInt().also { require(it in range) }
            require(input.readUTF() == "404MIX1")
            val marks = List(number(2..17)) { number(0..frames) }
            require(marks.zipWithNext().all { (a,b) -> b - a >= 64 })
            val count = marks.size - 1
            val selected = number(0 until count)
            val order = List(16) { number(0..15) }
            require(order.take(count).sorted() + order.drop(count) == (0..15).toList())
            val rev = mutableSetOf<Int>()
            val mixes = List(16) { i ->
                if (input.readBoolean()) {
                    require(i < count)
                    rev.add(i)
                }
                SliceMix(number(-24..24), number(-60..12), number(-100..100), number(0..500),
                    number(0..2000), input.readBoolean(), input.readUTF().also { require(it in listOf("SHOT","GATE","LOOP")) })
            }
            SlicerProject(SlicerSession.Edit(marks, selected, rev, mixes, order), number(30..300),
                input.readBoolean(), number(0..10), MasterColorMode.valueOf(input.readUTF()),
                input.readBoolean(), number(0..100), input.readBoolean())
        }
    }
}

internal fun DecodedAudio.mixId(): String {
    val crc = CRC32()
    val buf = ByteArray(8192)
    var pos = 0
    for (sample in pcmData) {
        val v = sample.toInt()
        buf[pos++] = v.toByte()
        buf[pos++] = (v ushr 8).toByte()
        if (pos >= buf.size) {
            crc.update(buf, 0, pos)
            pos = 0
        }
    }
    if (pos > 0) crc.update(buf, 0, pos)
    sourceCuts.forEach { crc.update(it.toString().toByteArray()) }
    return "$channels-$totalFrames-${crc.value}"
}

// Two one-pole crossovers at 220 Hz and 3 kHz. Accumulate energy independently per channel.
internal fun DecodedAudio.bandColors(check: () -> Unit): List<Color> {
    val safeChannels = channels.coerceAtLeast(1)
    val safeFrames = minOf(totalFrames, pcmData.size / safeChannels)
    if (safeFrames <= 0) return emptyList()
    val n = min(safeFrames, 16384)
    val slow = FloatArray(safeChannels)
    val fast = FloatArray(safeChannels)
    return List(n) { bin ->
        if (bin % 128 == 0) check()
        var bass = 0f
        var mid = 0f
        var high = 0f
        val startF = (bin.toLong() * safeFrames / n).toInt()
        val endF = ((bin + 1L) * safeFrames / n).toInt()
        for (f in startF until endF) {
            for (c in 0 until safeChannels) {
                val x = pcmData[f * safeChannels + c] / 32768f
                slow[c] += .0284f * (x - slow[c])
                fast[c] += .325f * (x - fast[c])
                bass += abs(slow[c])
                mid += abs(fast[c] - slow[c])
                high += abs(x - fast[c])
            }
        }
        val scale = .68f / maxOf(.00001f, bass, mid, high)
        Color(.3f + bass * scale, .3f + mid * scale, .3f + high * scale)
    }
}
