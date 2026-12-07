package com.dedanche.sp404companion.core.audio

import java.util.concurrent.CancellationException

object RenderCancellation {
    fun checkpoint(tick: Int) {
        if ((tick and 1023) == 0 && Thread.currentThread().isInterrupted) {
            throw CancellationException("DSP render interrupted")
        }
    }
}
