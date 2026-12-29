package com.dedanche.sp404companion.core.audio

import com.dedanche.sp404companion.core.usb.ExportRateConverter
import kotlin.math.roundToInt
import kotlin.math.sqrt
import kotlin.math.pow

/** A short set of playable strikes followed by one shared release at 48 kHz. */
class MalletPreviewSample private constructor(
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
        private const val strikeFrames = 2048
        private const val rotations = 4
        // Layer-major layout shared with AudioCore.h. Only the attacks are duplicated.
        private val velocities = intArrayOf(15, 43, 71, 99, 127)
        private val variants = velocities.size * rotations
        private val hardness = floatArrayOf(-.038f, .021f, -.012f, .043f)
        private val positions = floatArrayOf(.012f, -.024f, .029f, -.008f)

        fun patch(pad: KitPad): MalletBarPatch? =
            pad.malletPatch?.takeIf {
                it.refined && it.articulation != MalletArticulation.BOWED &&
                    pad.renderRecipe != null && pad.stereoPcm == null
            }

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
            val maxFrames = if (p.articulation == MalletArticulation.FLAM) 1152 else strikeFrames
            val frames = minOf(pad.pcm.size / 2, pcm.size / 2, maxFrames)
            if (frames < 32) return null
            val reference = rms(frames) { pcm[it] / 32768.0 }
            fun renderAttack(strike: MalletBarPatch, velocity: Int): FloatArray = SynthesisRenderProfile.at(recipe.profile) {
                if (recipe.profile == SynthesisRenderProfile.ORIGINAL) {
                    val master = MalletBarSynth.withDirectRate {
                        MalletBarSynth.renderPreviewAttack(strike, velocity, frames, checkCancelled)
                    }
                    KitShaper.contour(master, pad, recipe, DrumSynth.SAMPLE_RATE, checkCancelled)
                    MasterColorProcessor.processFloat(master, recipe.masterColor, DrumSynth.SAMPLE_RATE, checkCancelled)
                } else {
                    val master = MalletBarSynth.renderPreviewAttack(strike, velocity, frames + PREVIEW_ATTACK_LOOKAHEAD, checkCancelled)
                    // Shape both the RMS reference and every strike before color and downsampling.
                    KitShaper.contour(master, pad, recipe, OfflineRenderRate.HIGH, checkCancelled)
                    val colored = MasterColorProcessor.processFloat(master, recipe.masterColor, OfflineRenderRate.HIGH, checkCancelled)
                    ExportRateConverter.halfRate(colored, 1, checkCancelled)
                }
            }
            val base = renderAttack(dry, 120)
            val baseRms = rms(minOf(frames, base.size)) { base[it].toDouble() }.coerceAtLeast(1.0 / 32768)
            val referenceGain = (reference / baseRms).coerceIn(0.12, 8.0)
            val attacks = ShortArray(frames * variants)
            val keepStrikeTiming = p.articulation == MalletArticulation.ROLL || p.articulation == MalletArticulation.FLAM
            for ((layer, velocity) in velocities.withIndex()) {
                // Undo the renderer's gain curve before native velocity scaling.
                val gain = (referenceGain * liveVelocityGain(120) / liveVelocityGain(velocity)).coerceIn(.12, 8.0)
                for (alternate in 0 until rotations) {
                    // Keep the seed aligned across velocity layers for coherent interpolation.
                    // Preserve exact seed for ROLL/FLAM so secondary strike timing matches sample.pcm.
                    val strike = dry.copy(
                        malletHardness = dry.malletHardness + hardness[alternate],
                        strikePosition = dry.strikePosition + positions[alternate],
                        seed = if (keepStrikeTiming) dry.seed else dry.seed xor (alternate * 0x1742D5),
                        bodySeed = dry.cabinetSeed
                    )
                    checkCancelled()
                    val colored = renderAttack(strike, velocity)
                    val offset = (layer * rotations + alternate) * frames
                    for (i in 0 until minOf(frames, colored.size)) {
                        val raw = colored[i] * gain
                        val a = kotlin.math.abs(raw)
                        val limited = if (a <= 0.95) raw else {
                            kotlin.math.sign(raw) * (0.95 + 0.05 * kotlin.math.tanh((a - 0.95) / 0.05))
                        }
                        attacks[offset + i] = (limited * 32767.0).roundToInt().coerceIn(-32767, 32767).toShort()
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

        fun liveVelocityGain(velocity: Int): Double {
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
