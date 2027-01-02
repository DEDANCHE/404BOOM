package com.dedanche.sp404companion.core.usb

import android.content.SharedPreferences
import android.hardware.usb.UsbConstants
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbDeviceConnection
import android.hardware.usb.UsbEndpoint
import android.hardware.usb.UsbManager
import android.os.SystemClock
import kotlinx.coroutines.delay

internal class SharedPrefsReceiptStore(private val prefs: SharedPreferences) : Sp404ReceiptStore {
    override val all: Map<String, Any?> get() = prefs.all
    override fun getString(key: String, fallback: String?): String? = prefs.getString(key, fallback)
    override fun edit(): Sp404ReceiptEditor = Editor(prefs.edit())

    private class Editor(private val delegate: SharedPreferences.Editor) : Sp404ReceiptEditor {
        override fun putString(key: String, value: String): Sp404ReceiptEditor = apply { delegate.putString(key, value) }
        override fun remove(key: String): Sp404ReceiptEditor = apply { delegate.remove(key) }
        override fun commit(): Boolean = delegate.commit()
    }
}

/**
 * Thin Android USB Host adapter exposing an SP-404MKII CDC data stream as a [Sp404ByteLink].
 */
internal class AndroidSp404LinkOpener(
    private val usbManager: UsbManager?
) : Sp404LinkOpener<UsbDevice> {

    fun findSp404Device(): UsbDevice? =
        usbManager?.deviceList?.values?.firstOrNull { device ->
            device.vendorId == Sp404UsbProtocol.VENDOR_ID &&
                device.productId == Sp404UsbProtocol.PRODUCT_ID &&
                (0 until device.interfaceCount).any { idx ->
                    device.getInterface(idx).interfaceClass == UsbConstants.USB_CLASS_CDC_DATA
                }
        }

    fun hasPermission(device: UsbDevice): Boolean = usbManager?.hasPermission(device) == true

    override fun deviceIdentity(device: UsbDevice): String =
        runCatching { device.serialNumber }.getOrNull()?.takeIf { it.isNotBlank() }
            ?.let { "serial:$it" } ?: device.deviceName

    override suspend fun openLink(device: UsbDevice): Result<Sp404ByteLink> {
        val controlIf = (0 until device.interfaceCount)
            .map { device.getInterface(it) }
            .firstOrNull { it.interfaceClass == UsbConstants.USB_CLASS_COMM }
            ?: return Result.failure(IllegalStateException("USB CDC control interface not found"))

        val dataInterface = (0 until device.interfaceCount)
            .map { device.getInterface(it) }
            .firstOrNull { it.interfaceClass == UsbConstants.USB_CLASS_CDC_DATA }
            ?: return Result.failure(IllegalStateException("USB CDC data interface not found"))

        var epOut: UsbEndpoint? = null
        var epIn: UsbEndpoint? = null
        for (i in 0 until dataInterface.endpointCount) {
            val ep = dataInterface.getEndpoint(i)
            if (ep.type == UsbConstants.USB_ENDPOINT_XFER_BULK) {
                if (ep.direction == UsbConstants.USB_DIR_OUT) epOut = ep
                if (ep.direction == UsbConstants.USB_DIR_IN) epIn = ep
            }
        }
        if (epOut == null || epIn == null) {
            return Result.failure(IllegalStateException("USB Bulk endpoints missing"))
        }

        if (!hasPermission(device)) {
            return Result.failure(SecurityException("USB permission not granted"))
        }
        val conn = usbManager?.openDevice(device)
            ?: return Result.failure(IllegalStateException("Failed to open USB device"))

        var controlClaimed = false
        var dataClaimed = false
        return try {
            controlClaimed = conn.claimInterface(controlIf, true)
            if (!controlClaimed) throw IllegalStateException("Failed to claim USB CDC control interface")
            dataClaimed = conn.claimInterface(dataInterface, true)
            if (!dataClaimed) throw IllegalStateException("Failed to claim USB CDC data interface")

            // 921600 8N1 (validated against SparkyMK2 firmware v5.52 captures)
            val lineCoding = byteArrayOf(0x00, 0x10, 0x0E, 0x00, 0x00, 0x00, 0x08)
            val lcRes = conn.controlTransfer(0x21, 0x20, 0, controlIf.id, lineCoding, lineCoding.size, 500)
            if (lcRes != lineCoding.size) throw IllegalStateException("CDC SET_LINE_CODING failed ($lcRes)")
            val clsRes = conn.controlTransfer(0x21, 0x22, 0x03, controlIf.id, null, 0, 500) // DTR + RTS
            if (clsRes != 0) throw IllegalStateException("CDC SET_CONTROL_LINE_STATE failed ($clsRes)")
            delay(350)

            Result.success(AndroidUsbByteLink(conn, controlIf, dataInterface, epOut, epIn))
        } catch (t: Throwable) {
            if (dataClaimed) runCatching { conn.releaseInterface(dataInterface) }
            if (controlClaimed) runCatching { conn.releaseInterface(controlIf) }
            runCatching { conn.close() }
            if (t is kotlinx.coroutines.CancellationException) throw t
            Result.failure(t)
        }
    }

    private class AndroidUsbByteLink(
        private val conn: UsbDeviceConnection,
        private val controlIf: android.hardware.usb.UsbInterface,
        private val dataInterface: android.hardware.usb.UsbInterface,
        private val epOut: UsbEndpoint,
        private val epIn: UsbEndpoint
    ) : Sp404ByteLink {
        @Volatile
        private var open = true
        private var consecutiveFastErrors = 0

        override val isOpen: Boolean get() = open

        override fun write(data: ByteArray, offset: Int, length: Int): Int =
            conn.bulkTransfer(epOut, data, offset, length, 2500)

        override fun read(buffer: ByteArray, maxLength: Int, timeoutMs: Int): Int {
            val t0 = SystemClock.elapsedRealtime()
            val n = conn.bulkTransfer(epIn, buffer, maxLength, timeoutMs)
            if (n > 0) {
                consecutiveFastErrors = 0
                return n
            }
            if (n < 0 && (SystemClock.elapsedRealtime() - t0) < 5L) {
                consecutiveFastErrors++
                if (consecutiveFastErrors >= 8) {
                    open = false
                    return -1
                }
            } else {
                consecutiveFastErrors = 0
            }
            return 0
        }

        override fun drain(framer: Sp404StreamFramer, checkActive: () -> Unit) {
            val buf = ByteArray(4096)
            val deadline = SystemClock.elapsedRealtime() + 500
            for (read in 0 until 64) {
                checkActive()
                if (SystemClock.elapsedRealtime() >= deadline) break
                val n = conn.bulkTransfer(epIn, buf, buf.size, 20)
                check(n <= buf.size) { "Invalid USB drain length: $n" }
                checkActive()
                if (n <= 0) {
                    framer.clearQueues()
                    return
                }
            }
            throw IllegalStateException("USB input did not become idle during connection")
        }

        override fun close() {
            open = false
            runCatching { conn.releaseInterface(dataInterface) }
            runCatching { conn.releaseInterface(controlIf) }
            runCatching { conn.close() }
        }
    }
}
