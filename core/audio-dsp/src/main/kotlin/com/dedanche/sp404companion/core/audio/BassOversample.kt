package com.dedanche.sp404companion.core.audio

import kotlin.math.pow

/** Conservative peak pitch bound, including fast whip and pitch LFO. */
fun bassOversample(target: Double, origin: Double, punch: Double,
    drive: Double, shape: Double, wavefold: Boolean, ladder: Boolean): Int {
    val whip = if (punch > 4.0) minOf(6.0, punch * 0.24) else 0.0
    val peak = maxOf(target, origin) * 2.0.pow((maxOf(0.0, punch) + whip) / 12.0) * 1.0045
    if (OfflineRenderRate.isInteractivePreview) return 2
    return if (ladder || peak > 7200.0 || (drive > 0.35 && (wavefold || shape > 0.35 || peak > 110.0))) 4 else 2
}
