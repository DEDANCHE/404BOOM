package com.dedanche.sp404companion.core.usb

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.usb.UsbConstants
import android.hardware.usb.UsbManager
import android.os.BatteryManager
import android.os.Build
import com.dedanche.sp404companion.core.storage.UsbPowerBackend
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class UsbPowerMonitor(context: Context) : UsbPowerBackend {

    private val appContext = context.applicationContext
    private val usbManager = appContext.getSystemService(Context.USB_SERVICE) as? UsbManager

    private val _isSp404Connected = MutableStateFlow(false)
    val isSp404Connected: StateFlow<Boolean> = _isSp404Connected.asStateFlow()

    private val _isPowerDrainWarningActive = MutableStateFlow(false)
    override val isPowerDrainWarningActive: StateFlow<Boolean> = _isPowerDrainWarningActive.asStateFlow()

    @Volatile
    private var warningDismissedForConnection = false

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                UsbManager.ACTION_USB_DEVICE_ATTACHED,
                UsbManager.ACTION_USB_DEVICE_DETACHED -> checkConnectedDevices()
                Intent.ACTION_BATTERY_CHANGED -> evaluatePowerState(intent)
            }
        }
    }

    init {
        val filter = IntentFilter().apply {
            addAction(UsbManager.ACTION_USB_DEVICE_ATTACHED)
            addAction(UsbManager.ACTION_USB_DEVICE_DETACHED)
            addAction(Intent.ACTION_BATTERY_CHANGED)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            appContext.registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            appContext.registerReceiver(receiver, filter)
        }
        checkConnectedDevices()
    }

    override fun checkConnectedDevices() {
        val devices = usbManager?.deviceList ?: emptyMap()
        val foundSp404 = devices.values.any { device ->
            if (device.vendorId != Sp404UsbProtocol.VENDOR_ID) return@any false
            val isCdcControlDevice = device.productId == Sp404UsbProtocol.PRODUCT_ID &&
                (0 until device.interfaceCount).any { idx ->
                    device.getInterface(idx).interfaceClass == UsbConstants.USB_CLASS_CDC_DATA
                }
            val isAudioMidiDevice = device.productId == Sp404UsbProtocol.AUDIO_MIDI_PRODUCT_ID &&
                device.productName?.contains("SP-404", ignoreCase = true) == true
            isCdcControlDevice || isAudioMidiDevice
        }
        val wasConnected = _isSp404Connected.value
        _isSp404Connected.value = foundSp404
        if (!foundSp404 || (!wasConnected && foundSp404)) {
            warningDismissedForConnection = false
        }
        evaluatePowerState()
    }

    private fun evaluatePowerState(batteryIntent: Intent? = null) {
        if (!_isSp404Connected.value) {
            _isPowerDrainWarningActive.value = false
            return
        }
        val batteryStatusIntent = batteryIntent
            ?: appContext.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val status = batteryStatusIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val isDischarging = status == BatteryManager.BATTERY_STATUS_DISCHARGING ||
            status == BatteryManager.BATTERY_STATUS_NOT_CHARGING

        _isPowerDrainWarningActive.value = isDischarging && !warningDismissedForConnection
    }

    override fun dismissWarning() {
        warningDismissedForConnection = true
        _isPowerDrainWarningActive.value = false
    }

    override fun cleanup() {
        runCatching { appContext.unregisterReceiver(receiver) }
    }
}
