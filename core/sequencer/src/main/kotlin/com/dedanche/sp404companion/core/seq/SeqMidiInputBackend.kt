package com.dedanche.sp404companion.core.seq

import kotlinx.coroutines.flow.StateFlow
import java.io.Closeable

/** Pure-JVM MIDI input contract for live pad capture into the sequencer. */
interface SeqMidiInputBackend : Closeable {
    val connectedDevices: StateFlow<List<String>>
    fun start()
}

/** Pure MIDI byte-stream parser mapping SP-404MKII channel/note events (ch 1..10, notes 36..51) to pads. */
class SeqMidiInputParser(
    private val onNoteOn: (address: SeqAddress, velocity: Int, timestampNs: Long) -> Unit,
    private val onControlChange: ((channel: Int, cc: Int, value: Int) -> Unit)? = null,
    private val onPerformance: ((status: Int, key: Int, value: Int) -> Unit)? = null
) {
    private var runningStatus = 0
    private var inSysEx = false
    private var expectedDataBytes = 0
    private var data1 = -1

    fun feed(data: ByteArray, offset: Int, count: Int, timestampNs: Long) {
        if (offset < 0 || count <= 0 || offset >= data.size) return
        val end = offset + minOf(count, data.size - offset)
        for (i in offset until end) {
            val b = data[i].toInt() and 0xFF
            if (b >= 0xF8) {
                continue
            }
            if ((b and 0x80) != 0) {
                if (b == 0xF0) {
                    inSysEx = true
                    runningStatus = 0
                    expectedDataBytes = 0
                    data1 = -1
                    continue
                }
                if (b == 0xF7) {
                    inSysEx = false
                    runningStatus = 0
                    expectedDataBytes = 0
                    data1 = -1
                    continue
                }
                inSysEx = false
                if (b >= 0xF1) {
                    runningStatus = 0
                    expectedDataBytes = when (b) {
                        0xF2 -> 2
                        0xF1, 0xF3 -> 1
                        else -> 0
                    }
                    data1 = -1
                } else {
                    runningStatus = b
                    val kind = b and 0xF0
                    expectedDataBytes = if (kind == 0xC0 || kind == 0xD0) 1 else 2
                    data1 = -1
                }
                continue
            }

            if (inSysEx || expectedDataBytes == 0) continue

            if (expectedDataBytes == 1) {
                if ((runningStatus and 0xF0) == 0xD0) onPerformance?.invoke(runningStatus, -1, b)
                data1 = -1
                continue
            }

            if (data1 < 0) {
                data1 = b
            } else {
                val note = data1
                val velocity = b
                data1 = -1
                val kind = runningStatus and 0xF0
                val channel = runningStatus and 0x0F
                if (onPerformance != null && ((kind == 0x90 && velocity > 0) || kind == 0xA0 || kind == 0xB0)) {
                    onPerformance.invoke(runningStatus, note, velocity)
                    continue
                }
                if (kind == 0x90 && velocity > 0) {
                    if (channel in 0 until SEQ_BANKS && note in 36 until 36 + SEQ_PADS) {
                        onNoteOn(SeqAddress(channel, note - 36), velocity.coerceIn(1, 127), timestampNs)
                    }
                } else if (kind == 0xB0) {
                    onControlChange?.invoke(channel, note, velocity.coerceIn(0, 127))
                }
            }
        }
    }
}
