package com.dedanche.sp404companion

import com.dedanche.sp404companion.core.usb.ExportRateConverter
import com.dedanche.sp404companion.core.usb.Sp404UsbProtocol
import com.dedanche.sp404companion.core.usb.WavBitFormat
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import org.junit.Test
import org.junit.Assert.*

class ExportRateRegressionTest {
    @Test fun downsamplingMatchesClampedFirAtBoundariesAndInTheInterior() {
        val radius = 31
        val taps = DoubleArray(2 * radius + 1) { i ->
            val x = i - radius
            val sinc = if (x == 0) 0.43 else sin(PI * 0.43 * x) / (PI * x)
            val u = x.toDouble() / (radius + 1)
            val window = 0.42 + 0.5 * cos(PI * u) + 0.08 * cos(2.0 * PI * u)
            sinc * window
        }.let { raw -> val sum = raw.sum(); DoubleArray(raw.size) { raw[it] / sum } }
        for (channels in 1..2) {
            for (frames in listOf(0, 1, 2, 31, 62, 63, 64, 65, 511, 2048)) {
                val input = FloatArray(frames * channels) { i ->
                    if (i % 67 == 0) Float.NaN else (sin(i * 0.17) * cos(i * 0.03)).toFloat()
                }
                val expected = IntArray((frames / 2 + frames % 2) * channels) { index ->
                    val center = (index / channels) * 2
                    val ch = index % channels
                    var sum = 0.0
                    for (tap in taps.indices) {
                        val src = (center + tap - radius).coerceIn(0, frames - 1)
                        val sample = input[src * channels + ch]
                        sum += (if (sample.isFinite()) sample.toDouble() else 0.0) * taps[tap]
                    }
                    sum.toFloat().toRawBits()
                }
                val output = ExportRateConverter.halfRate(input, channels)
                assertArrayEquals(expected, IntArray(output.size) { output[it].toRawBits() })
            }
        }
    }

    @Test fun supportedFormatsAndMigration() {
        assertEquals(listOf(WavBitFormat.PCM_16BIT, WavBitFormat.PCM_24BIT), WavBitFormat.exportFormats)
        assertEquals(setOf(WavBitFormat.PCM_24BIT), WavBitFormat.normalizeExports(setOf(WavBitFormat.FLOAT_32BIT)))
    }
    @Test fun monoAndStereoPreserveDurationAndChannels() {
        for (ch in 1..2) {
            val input = FloatArray(480 * ch) { if (it % ch == 0) .2f else -.3f }
            val output = ExportRateConverter.doubleRate(input, ch)
            assertEquals(input.size * 2, output.size)
            output.forEachIndexed { i, sample -> assertEquals(input[i % ch], sample, 1e-6f) }
            val wav = Sp404UsbProtocol.floatPcmToWav(output, WavBitFormat.PCM_24BIT, 96000, ch)
            val header = ByteBuffer.wrap(wav).order(ByteOrder.LITTLE_ENDIAN)
            assertEquals(96000, header.getInt(24))
            assertEquals(24, header.getShort(34).toInt())
            assertEquals(ch, header.getShort(22).toInt())
            assertEquals(96000 * ch * 3, header.getInt(28))
            assertEquals(output.size * 3, header.getInt(40))
        }
    }
}
