package com.dedanche.sp404companion.core.audio

import com.dedanche.sp404companion.core.usb.ExportRateConverter
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** Velocity and alternate strikes, with a single tail owned by the native sample. */
class FmPreviewSample private constructor(
    override val attacks: ShortArray,
    val frames: Int
) : PreparedPadPreview {
    companion object {
        const val VARIANTS = 6
        private val velocities = intArrayOf(46, 82, 120)

        fun patch(pad: KitPad): FmDrumPatch? =
            pad.fmPatch?.takeIf { it.refined && pad.renderRecipe != null && pad.stereoPcm == null }

        fun attackFrames(pcmFrames: Int): Int = (pcmFrames / 2).coerceAtMost(3072)

        fun choke(patch: FmDrumPatch): Int = when {
            patch.voice == DrumVoice.OPEN_HAT -> 1
            patch.voice != DrumVoice.CLOSED_HAT -> 0
            patch.articulation == VoiceArticulation.PEDAL -> 3
            else -> 2
        }

        fun build(pad: KitPad, checkCancelled: () -> Unit = {}): FmPreviewSample? {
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
            AudioRenderWorkers.mapIndexed((0 until VARIANTS).toList()) { variant, _ ->
                checkCancelled()
                val layer = variant / 2
                val alternate = variant and 1
                val velocity = velocities[layer]
                val direction = if (alternate == 0) -1f else 1f
                val strike = patch.copy(
                    level = 1f,
                    seed = if (alternate == 0) patch.seed else patch.seed xor 0x6A09E660,
                    mod1Index = patch.mod1Index * (1f + direction * .045f),
                    mod2Index = patch.mod2Index * (1f - direction * .035f),
                    phaseStartDeg = if (patch.voice == DrumVoice.KICK) patch.phaseStartDeg
                        else (patch.phaseStartDeg + direction * 4f + 360f) % 360f
                )
                val rate = OfflineRenderRate.HIGH
                val colored = SynthesisRenderProfile.at(recipe.profile) {
                    val raw = FmVoiceRenderer.renderPreviewAttack(strike, velocity, frames + PREVIEW_ATTACK_LOOKAHEAD, rate, checkCancelled)
                    val polished = KitShaper.applyVoiceSpectralPolishFloat(raw, pad, rate, checkCancelled, inPlace = true)
                    KitShaper.contour(polished, pad, recipe, rate, checkCancelled)
                    val master = MasterColorProcessor.processFloat(polished, recipe.masterColor, rate, checkCancelled, inPlace = true)
                    ExportRateConverter.halfRate(master, 1, checkCancelled)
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
                    patch.previewHeadroom.peak / peak.coerceAtLeast(1e-5f).toDouble()
                )
                // Each worker writes exclusively to its disjoint slice of attacks.
                val offset = variant * frames
                for (i in 0 until count) {
                    val x = colored[i]
                    attacks[offset + i] = if (x.isFinite()) (x * gain * 32767.0).roundToInt().coerceIn(-32767, 32767).toShort() else 0
                }
            }
            return FmPreviewSample(attacks, frames)
        }
    }
}
