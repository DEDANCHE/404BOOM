package com.dedanche.sp404companion.core.audio
import kotlin.math.roundToInt
object KitHeadroom {
    fun matchHeadroom(
        pcm: ShortArray, targetRmsDbfs: Float = -15f, postGain: Double = 1.0,
        checkCancelled: () -> Unit = {}
    ): ShortArray {
        if (pcm.isEmpty() || !targetRmsDbfs.isFinite()) return pcm
        val safePostGain = if (postGain.isFinite()) postGain.coerceIn(0.0, 1.0) else 1.0
        if (safePostGain <= 0.0) return ShortArray(pcm.size)
        var peakAbs = 0
        for (i in pcm.indices) {
            if (i % 4096 == 0) checkCancelled()
            val s = pcm[i]
            val a = kotlin.math.abs(s.toInt())
            if (a > peakAbs) peakAbs = a
        }
        if (peakAbs <= 1) return if (safePostGain < 0.99999) ShortArray(pcm.size) { (pcm[it] * safePostGain).roundToInt().toShort() } else pcm

        // Compute RMS over active samples (>= 1% of peak) so trailing silence does not inflate gain.
        val activeThreshold = (peakAbs * 0.01).coerceAtLeast(2.0)
        var sumSq = 0.0
        var activeCount = 0
        for (i in pcm.indices) {
            if (i % 4096 == 0) checkCancelled()
            val s = pcm[i]
            val v = s.toInt()
            val a = kotlin.math.abs(v)
            if (a >= activeThreshold) {
                sumSq += v.toDouble() * v
                activeCount++
            }
        }
        fun finishUnscaled(): ShortArray =
            if (safePostGain < 0.99999) ShortArray(pcm.size) { (pcm[it] * safePostGain).roundToInt().toShort() } else pcm
        if (activeCount == 0) return finishUnscaled()
        val currentRms = kotlin.math.sqrt(sumSq / activeCount)
        if (currentRms <= 1.0) return finishUnscaled()

        val currentDbfs = 20.0 * kotlin.math.log10(currentRms / 32767.0)
        val gainDb = (targetRmsDbfs - currentDbfs).coerceIn(-18.0, 12.0)
        val maxLinearBeforeSoftLimit = (32767.0 * 1.15) / peakAbs
        val gain = minOf(Math.pow(10.0, gainDb / 20.0), maxLinearBeforeSoftLimit)
        val inv32767 = gain / 32767.0
        val outScale = 32767.0 * safePostGain

        val out = ShortArray(pcm.size)
        for (i in pcm.indices) {
            if (i % 4096 == 0) checkCancelled()
            val limited = SynthAudioCommon.softLimit(pcm[i] * inv32767) * outScale
            out[i] = limited.roundToInt().coerceIn(-32767, 32767).toShort()
        }
        return out
    }

    /**
     * Float32 counterpart to [matchHeadroom] preserving full IEEE-754 precision.
     */
    fun matchHeadroomFloat(
        pcm: FloatArray, targetRmsDbfs: Float = -15f, postGain: Double = 1.0,
        checkCancelled: () -> Unit = {},
        inPlace: Boolean = false,
        crestDb: Double = 0.0,
        sampleRate: Int = DrumSynth.SAMPLE_RATE
    ): FloatArray {
        if (pcm.isEmpty() || !targetRmsDbfs.isFinite()) return pcm
        val safePostGain = if (postGain.isFinite()) postGain.coerceIn(0.0, 1.0) else 1.0
        if (safePostGain <= 0.0) {
            return if (inPlace) {
                pcm.fill(0f)
                pcm
            } else OfflineFloatAdmission.floats(pcm.size)
        }
        var peakAbs = 0.0
        var hasNonFinite = false
        var onset = -1
        val window = if (crestDb.isFinite() && crestDb > 0.0) (sampleRate * .12).toInt().coerceAtLeast(1) else 0
        var frontEnergy = 0.0
        for (i in pcm.indices) {
            RenderCancellation.checkpoint(i)
            if ((i and 1023) == 0) checkCancelled()
            val s = pcm[i]
            if (!s.isFinite()) {
                hasNonFinite = true
                continue
            }
            val a = kotlin.math.abs(s.toDouble())
            if (a > peakAbs) peakAbs = a
        }
        fun finishUnscaled(): FloatArray {
            if (safePostGain < 0.99999) {
                val out = if (inPlace) pcm else OfflineFloatAdmission.floats(pcm.size)
                for (i in pcm.indices) {
                    RenderCancellation.checkpoint(i)
                    if ((i and 1023) == 0) checkCancelled()
                    out[i] = if (pcm[i].isFinite()) (pcm[i] * safePostGain).toFloat() else 0f
                }
                return out
            }
            if (!hasNonFinite) return pcm
            val out = if (inPlace) pcm else OfflineFloatAdmission.floats(pcm.size)
            for (i in pcm.indices) {
                RenderCancellation.checkpoint(i)
                if ((i and 1023) == 0) checkCancelled()
                out[i] = if (pcm[i].isFinite()) pcm[i] else 0f
            }
            return out
        }
        if (peakAbs <= 1e-5) return finishUnscaled()

        val activeThreshold = maxOf(peakAbs * 0.01, 2.0 / 32767.0)
        var sumSq = 0.0
        var activeCount = 0
        for (i in pcm.indices) {
            RenderCancellation.checkpoint(i)
            if ((i and 1023) == 0) checkCancelled()
            val s = pcm[i]
            val v = if (s.isFinite()) s.toDouble() else 0.0
            val a = kotlin.math.abs(v)
            if (window > 0) {
                if (onset < 0 && a >= peakAbs * .03) onset = i
                if (onset >= 0 && i - onset < window) frontEnergy += v * v
            }
            if (a >= activeThreshold) {
                sumSq += v * v
                activeCount++
            }
        }
        if (activeCount == 0) return finishUnscaled()
        val currentRms = kotlin.math.sqrt(sumSq / activeCount)
        if (currentRms <= 1e-5) return finishUnscaled()

        val currentDbfs = 20.0 * kotlin.math.log10(currentRms)
        // Small density trim before limiting. Leave patch gain and velocity relationships intact.
        val trimDb = if (frontEnergy > 0.0 && crestDb.isFinite()) {
            val measured = 10.0 * kotlin.math.log10(peakAbs * peakAbs * window / frontEnergy)
            ((measured - crestDb) * .16).coerceIn(-.85, .60)
        } else 0.0
        val gainDb = (targetRmsDbfs - currentDbfs + trimDb).coerceIn(-18.0, 12.0)
        val maxLinearBeforeSoftLimit = 1.15 / peakAbs
        val gain = minOf(Math.pow(10.0, gainDb / 20.0), maxLinearBeforeSoftLimit)

        val out = if (inPlace) pcm else OfflineFloatAdmission.floats(pcm.size)
        for (i in pcm.indices) {
            RenderCancellation.checkpoint(i)
            if ((i and 1023) == 0) checkCancelled()
            val s = if (pcm[i].isFinite()) pcm[i].toDouble() else 0.0
            val limited = SynthAudioCommon.softLimit(s * gain) * safePostGain
            out[i] = limited.toFloat()
        }
        return out
    }
}
