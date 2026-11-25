package com.dedanche.sp404companion

import com.dedanche.sp404companion.core.usb.ExportRateConverter
import com.dedanche.sp404companion.core.usb.Sp404UsbProtocol
import com.dedanche.sp404companion.core.usb.WavBitFormat
import java.nio.ByteBuffer
import java.nio.ByteOrder
import org.junit.Test
import org.junit.Assert.*

class ExportRateRegressionTest {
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
