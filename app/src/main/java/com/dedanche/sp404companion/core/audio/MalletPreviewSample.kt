package com.dedanche.sp404companion.core.audio

import com.dedanche.sp404companion.core.usb.ExportRateConverter
import kotlin.math.roundToInt
import kotlin.math.sqrt
import kotlin.math.pow

/** A short set of playable strikes followed by one shared release at 48 kHz. */
internal class MalletPreviewSample private constructor(
    val pcm: ShortArray,
    override val attacks: ShortArray,
    val attackFrames: Int,
    val tubeHz: Float,
    val tubeQ: Float,
    val motorHz: Float,
    val motorDepth: Float,
    private val ownsPcm: Boolean
) : PreparedPadPreview {
    override val bytes: Long get() = super.bytes + if (ownsPcm) pcm.size * 2L else 0L

    companion object {
        private const val strikeFrames = 3072
        private const val variants = 6
        private val velocities = intArrayOf(46, 82, 120)

        fun patch(pad: KitPad): MalletBarPatch? =
            pad.malletPatch?.takeIf { it.refined && pad.renderRecipe != null && pad.stereoPcm == null }

        fun extraFrames(size: Int, patch: MalletBarPatch?): Int =
            if (patch == null) 0 else (size / 2).coerceAtMost(strikeFrames) * variants

        fun build(pad: KitPad, checkCancelled: () -> Unit = {}): MalletPreviewSample? {
            val p = patch(pad)?.validated() ?: return null
            if (pad.pcm.size < 64) return null
            checkCancelled()
            val recipe = checkNotNull(pad.renderRecipe)
            val vibe = p.instrument == MalletInstrument.VIBRAPHONE
            val dry = if (vibe) p.copy(vibMotorHz = 0f) else p
            val pcm = if (p.motorDepth > 0f) {
                // Keep the stored/exported strike for offline use. Live playback applies the running motor.
                KitShaper.recreatePad(pad.copy(malletPatch = dry), checkCancelled).pcm
            } else pad.pcm
            val frames = minOf(pad.pcm.size / 2, pcm.size / 2, strikeFrames)
            if (frames < 32) return null
            val reference = rms(frames) { pcm[it] / 32768.0 }
            fun renderAttack(strike: MalletBarPatch, velocity: Int): FloatArray = SynthesisRenderProfile.at(recipe.profile) {
                val master = MalletBarSynth.renderPreviewAttack(strike, velocity, frames + PREVIEW_ATTACK_LOOKAHEAD, checkCancelled)
                val colored = MasterColorProcessor.processFloat(master, recipe.masterColor, OfflineRenderRate.HIGH, checkCancelled)
                ExportRateConverter.halfRate(colored, 1, checkCancelled)
            }
            val base = renderAttack(dry, 120)
            val baseRms = rms(minOf(frames, base.size)) { base[it].toDouble() }.coerceAtLeast(1.0 / 32768)
            val referenceGain = (reference / baseRms).coerceIn(0.12, 4.0)
            val attacks = ShortArray(frames * variants)
            for ((layer, velocity) in velocities.withIndex()) {
                for (alternate in 0..1) {
                    val direction = if (alternate == 0) -1f else 1f
                    val strike = dry.copy(
                        malletHardness = dry.malletHardness + direction * 0.035f,
                        strikePosition = dry.strikePosition + direction * 0.021f
                    )
                    checkCancelled()
                    val colored = renderAttack(strike, velocity)
                    val velocityGain = liveVelocityGain(velocity) / liveVelocityGain(120)
                    val gain = (referenceGain * velocityGain).coerceIn(0.12, 4.0)
                    val offset = (layer * 2 + alternate) * frames
                    for (i in 0 until minOf(frames, colored.size)) {
                        attacks[offset + i] = (colored[i] * gain * 32767).roundToInt().coerceIn(-32767, 32767).toShort()
                    }
                }
            }
            return MalletPreviewSample(
                pcm, attacks, frames,
                if (vibe) p.fundamentalHz * p.resonatorDetune else 0f,
                if (vibe) p.resonatorQ else 0f,
                p.motorHz,
                p.motorDepth,
                ownsPcm = pcm !== pad.pcm
            )
        }

        internal fun liveVelocityGain(velocity: Int): Double {
            val normalized = velocity.coerceIn(1, 127).toDouble() / 127.0
            return 0.30 + 0.70 * normalized.pow(1.22)
        }

        private inline fun rms(count: Int, sampleAt: (Int) -> Double): Double {
            if (count == 0) return 0.0
            var squareSum = 0.0
            for (i in 0 until count) {
                val sample = sampleAt(i)
                squareSum += sample * sample
            }
            return sqrt(squareSum / count)
        }
    }
}
