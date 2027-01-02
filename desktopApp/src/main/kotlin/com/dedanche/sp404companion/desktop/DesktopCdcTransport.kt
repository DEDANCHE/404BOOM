package com.dedanche.sp404companion.desktop

import com.dedanche.sp404companion.core.usb.Sp404ByteLink
import com.dedanche.sp404companion.core.usb.Sp404LinkOpener
import com.dedanche.sp404companion.core.usb.Sp404StreamFramer
import com.dedanche.sp404companion.core.usb.UsbSamplerDevice
import com.fazecast.jSerialComm.SerialPort
import kotlinx.coroutines.delay

/**
 * Thin Windows Desktop serial-CDC adapter exposing an SP-404MKII COM port as a [Sp404ByteLink].
 */
internal object DesktopSp404LinkOpener : Sp404LinkOpener<UsbSamplerDevice> {
    override fun deviceIdentity(device: UsbSamplerDevice): String = device.deviceName

    override suspend fun openLink(device: UsbSamplerDevice): Result<Sp404ByteLink> {
        val conn = WindowsSamplerPort.resolve(device)
            ?: return Result.failure(IllegalStateException("SP-404MKII USB port changed or disconnected"))
        if (!conn.openPort()) {
            return Result.failure(IllegalStateException("Cannot open SP-404MKII COM port. Close other sampler apps."))
        }
        return try {
            check(
                conn.setComPortParameters(921600, 8, SerialPort.ONE_STOP_BIT, SerialPort.NO_PARITY) &&
                    conn.setFlowControl(SerialPort.FLOW_CONTROL_DISABLED) &&
                    conn.setComPortTimeouts(
                        SerialPort.TIMEOUT_READ_SEMI_BLOCKING or SerialPort.TIMEOUT_WRITE_BLOCKING,
                        100,
                        2500
                    ) &&
                    conn.setDTR() && conn.setRTS()
            ) { "SP-404MKII USB CDC setup failed" }
            delay(350)
            Result.success(DesktopSerialByteLink(conn))
        } catch (t: Throwable) {
            runCatching { conn.closePort() }
            if (t is kotlinx.coroutines.CancellationException) throw t
            Result.failure(t)
        }
    }

    private class DesktopSerialByteLink(private val conn: SerialPort) : Sp404ByteLink {
        override val isOpen: Boolean get() = conn.isOpen

        override fun write(data: ByteArray, offset: Int, length: Int): Int =
            conn.writeBytes(data, length, offset)

        override fun read(buffer: ByteArray, maxLength: Int, timeoutMs: Int): Int =
            conn.readBytes(buffer, maxLength)

        override fun drain(framer: Sp404StreamFramer, checkActive: () -> Unit) {
            val buf = ByteArray(4096)
            val deadline = (System.nanoTime() / 1_000_000L) + 1_000
            for (read in 0 until 64) {
                checkActive()
                if ((System.nanoTime() / 1_000_000L) >= deadline) break
                val n = conn.readBytes(buf, buf.size)
                if (n < 0 || !conn.isOpen) throw IllegalStateException("USB disconnected during endpoint drain ($n)")
                check(n <= buf.size) { "Invalid USB drain length: $n" }
                checkActive()
                if (n == 0) {
                    framer.clearQueues()
                    return
                }
            }
            throw IllegalStateException("USB input did not become idle during connection")
        }

        override fun close() {
            runCatching { conn.closePort() }
        }
    }
}
