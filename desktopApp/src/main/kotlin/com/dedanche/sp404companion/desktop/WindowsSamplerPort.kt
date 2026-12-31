package com.dedanche.sp404companion.desktop

import com.dedanche.sp404companion.core.storage.KeyValueStore
import com.dedanche.sp404companion.core.usb.Sp404UsbProtocol
import com.dedanche.sp404companion.core.usb.UsbSamplerDevice
import com.fazecast.jSerialComm.SerialPort

/** Never probe arbitrary COM ports. Multiple matches require the user to disconnect the others. */
internal object WindowsSamplerPort {
    private fun candidate(): SerialPort? {
        if (!System.getProperty("os.name").startsWith("Windows", ignoreCase = true)) return null
        return try {
            SerialPort.getCommPorts().singleOrNull {
                it.getVendorID() == Sp404UsbProtocol.VENDOR_ID && it.getProductID() == Sp404UsbProtocol.PRODUCT_ID
            }
        } catch (_: LinkageError) {
            null
        } catch (_: Exception) {
            null
        }
    }

    private fun identity(port: SerialPort): UsbSamplerDevice {
        val serial = port.serialNumber?.trim()?.takeUnless { it.isBlank() || it.equals("unknown", true) }
        val name = port.systemPortName
        val id = if (serial != null) "serial:$serial" else "CDC:$name:${port.portLocation}"
        return UsbSamplerDevice(id, name.hashCode(), port.getVendorID(), port.getProductID())
    }

    fun find(): UsbSamplerDevice? = candidate()?.let(::identity)
    fun resolve(ref: UsbSamplerDevice): SerialPort? = candidate()?.takeIf { identity(it) == ref }
}

/** Persist flash/SD recovery records in the same atomic store as the export sequence. */
internal class TransferReceipts(private val store: KeyValueStore) {
    val all get() = store.all()
    fun getString(key: String, fallback: String?): String? = all[key] as? String ?: fallback
    fun edit() = Editor(store)

    class Editor(private val store: KeyValueStore) {
        private val changes = linkedMapOf<String, Any?>()
        fun putString(key: String, value: String) = apply { changes[key] = value }
        fun remove(key: String) = apply { changes[key] = null }
        fun commit() = store.commit(changes)
    }
}
