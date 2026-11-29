package com.dedanche.sp404companion

import com.dedanche.sp404companion.core.storage.PcmStorageIo
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class PcmBlockStorageTest {
    @get:Rule val temp = TemporaryFolder()

    @Test fun pcmAndFloatSidecarsPreserveBytesAcrossBlockBoundaries() {
        val file = temp.newFile("pad.pcm")
        val pcm = ShortArray(16_391) { (it * 1301).toShort() }
        val floats = FloatArray(pcm.size) { if (it % 3 == 0) -0.0f else pcm[it] / 32768f }
        PcmStorageIo.writeShortArrayLE(file, pcm)
        PcmStorageIo.writeFloatAudio(file, floats)

        val expectedPcm = ByteBuffer.allocate(pcm.size * 2).order(ByteOrder.LITTLE_ENDIAN)
        pcm.forEach { expectedPcm.putShort(it) }
        assertArrayEquals(expectedPcm.array(), file.readBytes())
        assertArrayEquals(pcm, PcmStorageIo.readShortArrayLE(file))

        val expectedFloat = ByteBuffer.allocate(floats.size * 4).order(ByteOrder.LITTLE_ENDIAN)
        floats.forEach { expectedFloat.putFloat(it) }
        assertArrayEquals(expectedFloat.array(), PcmStorageIo.floatFile(file).readBytes())
        val restored = requireNotNull(PcmStorageIo.readFloatAudio(file))
        assertArrayEquals(floats.map { it.toRawBits() }.toIntArray(), restored.map { it.toRawBits() }.toIntArray())

        PcmStorageIo.writeShortArrayLE(file, shortArrayOf(-1, 1))
        assertNull(PcmStorageIo.readFloatAudio(file))
        assertArrayEquals(shortArrayOf(-1, 1), PcmStorageIo.readShortArrayLE(file))
    }

    @Test fun malformedSamplesAreRejectedAlongsideValidEmptyPcm() {
        val file = temp.newFile("edge.pcm")
        assertArrayEquals(shortArrayOf(), PcmStorageIo.readShortArrayLE(file))
        file.writeBytes(byteArrayOf(0, 0, 1))
        assertNull(PcmStorageIo.readShortArrayLE(file))
        RandomAccessFile(file, "rw").use { it.setLength(8 * 1024 * 1024L + 2) }
        assertNull(PcmStorageIo.readShortArrayLE(file))

        val pcm = File(temp.root, "audio_stereo.pcm")
        PcmStorageIo.writeNewSessionPcm(pcm, ShortArray(8_196))
        PcmStorageIo.writeNewSessionFloat(pcm, FloatArray(8_196))
        RandomAccessFile(PcmStorageIo.floatFile(pcm), "rw").use {
            it.seek(4096L * Float.SIZE_BYTES)
            it.writeInt(Integer.reverseBytes(Float.NaN.toRawBits()))
        }
        assertThrows(IllegalStateException::class.java) { PcmStorageIo.readSessionFloat(pcm) }
    }
}
