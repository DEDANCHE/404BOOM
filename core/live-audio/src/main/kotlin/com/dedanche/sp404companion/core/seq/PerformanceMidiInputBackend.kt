package com.dedanche.sp404companion.core.seq

import kotlinx.coroutines.flow.StateFlow
import java.io.Closeable

/** Pure-JVM external MIDI input contract for live pad triggering, pressure damping, and MIDI Learn. */
interface PerformanceMidiInputBackend : Closeable {
    val connectedDevices: StateFlow<List<String>>
    fun start()
}

/** Sequencer-free MIDI byte-stream parser handling running status, note-on, aftertouch, and CC. */
class PerformanceMidiInputParser(
    private val onPerformance: (status: Int, key: Int, value: Int) -> Unit
) {
    private var runningStatus = 0
    private var inSysEx = false
    private var expectedDataBytes = 0
    private var data1 = -1

    fun feed(data: ByteArray, offset: Int, count: Int) {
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
                if ((runningStatus and 0xF0) == 0xD0) onPerformance(runningStatus, -1, b)
                else if (runningStatus == 0) expectedDataBytes = 0
                data1 = -1
                continue
            }

            if (data1 < 0) {
                data1 = b
            } else {
                val key = data1
                val value = b
                data1 = -1
                if (runningStatus == 0) {
                    expectedDataBytes = 0
                    continue
                }
                val kind = runningStatus and 0xF0
                if ((kind == 0x90 && value > 0) || kind == 0xA0 || kind == 0xB0) {
                    onPerformance(runningStatus, key, value)
                }
            }
        }
    }
}
