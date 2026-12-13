package com.dedanche.sp404companion.core.usb

data class UsbSamplerDevice(
    val deviceName: String,
    val deviceId: Int,
    val vendorId: Int,
    val productId: Int,
)
