package com.dedanche.sp404companion.core.audio

import com.dedanche.sp404companion.core.usb.ExportRateConverter
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** Multi-velocity & round-robin live attack layers for `[VA]` (`DrumPatch`), reusing AudioCore's 3-layer interpolator. */
class VaPreviewSample private constructor(
    override val attacks: ShortArray,
    val frames: Int
) : PreparedPadPreview {
    companion object {
        const val VARIANTS = 6
        private val velocities = intArrayOf(46, 82, 120)

        fun patch(pad: KitPad): DrumPatch? =
            pad.drumPatch?.takeIf { pad.renderRecipe != null && pad.stereoPcm == null }

        fun attackFrames(pcmFrames: Int): Int = (pcmFrames / 2).coerceAtMost(2048)

        fun build(pad: KitPad, checkCancelled: () -> Unit = {}): VaPreviewSample? {
            val patch = patch(pad) ?: return null
            val frames = attackFrames(pad.pcm.size)
            if (frames < 32) return null
            val recipe = checkNotNull(pad.renderRecipe)
            var power = 0.0
            for (i in 0 until frames) {
                val x = pad.pcm[i] / 32768.0
                power += x * x
            }
            val baseline = sqrt(power / frames)
            val attacks = ShortArray(frames * VARIANTS)
            val isKick = patch.voice == DrumVoice.KICK
            AudioRenderWorkers.mapIndexed((0 until VARIANTS).toList()) { variant, _ ->
                checkCancelled()
                val layer = variant / 2
                val alternate = variant and 1
                val velocity = velocities[layer]
                val strike = patch.copy(
                    level = 1f,
                    seed = when {
                        alternate == 0 || isKick -> patch.seed
                        // Preserve low 4 bits on TR-606 so Math.floorMod(seed - 60600, 16) keeps the same voiceId.
                        patch.rhythmModel == VaRhythmModel.TR606 -> patch.seed xor 0x517CC1B0
                        else -> patch.seed xor 0x517CC1B7
                    },
                    analogDrift = if (alternate == 0) patch.analogDrift else (patch.analogDrift + 0.08f).coerceAtMost(1f)
                )
                val colored = SynthesisRenderProfile.at(recipe.profile) {
                    if (recipe.profile == SynthesisRenderProfile.ORIGINAL) {
                        OfflineRenderRate.at(DrumSynth.SAMPLE_RATE) {
                            val raw = VaVoiceRenderer.renderPreviewAttack(strike, velocity, frames + PREVIEW_ATTACK_LOOKAHEAD, checkCancelled)
                            val polished = KitShaper.applyVoiceSpectralPolishFloat(raw, pad, DrumSynth.SAMPLE_RATE, checkCancelled, inPlace = true)
                            KitShaper.contour(polished, pad, recipe, DrumSynth.SAMPLE_RATE, checkCancelled)
                            MasterColorProcessor.processFloat(polished, recipe.masterColor, DrumSynth.SAMPLE_RATE, checkCancelled, inPlace = true)
                        }
                    } else {
                        val master = OfflineRenderRate.at(OfflineRenderRate.HIGH) {
                            val raw = VaVoiceRenderer.renderPreviewAttack(strike, velocity, (frames + PREVIEW_ATTACK_LOOKAHEAD) * 2, checkCancelled)
                            val polished = KitShaper.applyVoiceSpectralPolishFloat(raw, pad, OfflineRenderRate.HIGH, checkCancelled, inPlace = true)
                            KitShaper.contour(polished, pad, recipe, OfflineRenderRate.HIGH, checkCancelled)
                            MasterColorProcessor.processFloat(polished, recipe.masterColor, OfflineRenderRate.HIGH, checkCancelled, inPlace = true)
                        }
                        ExportRateConverter.halfRate(master, 1, checkCancelled)
                    }
                }
                val count = minOf(frames, colored.size)
                var energy = 0.0
                var peak = 0f
                for (i in 0 until count) {
                    val x = colored[i]
                    if (!x.isFinite()) continue
                    energy += x.toDouble() * x
                    peak = maxOf(peak, kotlin.math.abs(x))
                }
                val gain = minOf(
                    (baseline / sqrt(energy / maxOf(1, count)).coerceAtLeast(1e-5)).coerceAtMost(4.0),
                    0.95 / peak.coerceAtLeast(1e-5f).toDouble()
                )
                val offset = variant * frames
                for (i in 0 until count) {
                    val x = colored[i]
                    val scaled = if (x.isFinite()) x * gain * 32767.0 else 0.0
                    attacks[offset + i] = scaled.roundToInt().coerceIn(-32767, 32767).toShort()
                }
            }
            return VaPreviewSample(attacks, frames)
        }
    }
}
