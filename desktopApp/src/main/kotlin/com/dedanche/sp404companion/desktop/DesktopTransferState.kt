package com.dedanche.sp404companion.desktop

import com.dedanche.sp404companion.core.usb.*

import com.dedanche.sp404companion.core.audio.KitPad

internal data class FlashTarget(val device: String, val project: Int, val bank: Char)

internal data class FlashReceipt(
    val pads: List<KitPad>,
    val routing: BusFxRoutingMode,
    val bass: Boolean,
    val stereo: Boolean,
    val fingerprint: String,
    val attempts: MutableMap<Int, FlashPadAttempt> = mutableMapOf(),
    val confirmed: MutableSet<Int> = mutableSetOf(),
    var ownerRecorded: Boolean = false,
    var completedBpm: Int? = null
)

internal data class FlashPadAttempt(
    val originalBlock: ByteArray,
    val stagingPath: String,
    var publishStarted: Boolean = false,
    var metadataStarted: Boolean = false
)

internal data class SdStage(
    val path: String,
    val files: MutableList<String> = mutableListOf(),
    val destination: String? = null,
    val receiptKey: String? = null
)

internal data class PublishedSdBank(val receiptKey: String, val path: String)
