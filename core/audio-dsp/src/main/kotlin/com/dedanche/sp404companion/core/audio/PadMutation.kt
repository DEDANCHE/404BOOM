package com.dedanche.sp404companion.core.audio

import kotlin.random.Random

/** Only edit parameters exposed by the current voice. Keep its excitation seed and tuning. */
enum class MutationTarget { ALL, BODY, ATTACK, TAIL, TEXTURE, COLOR, MORPH, RESTORE }

object PadMutation {
    private val groups = mapOf(
        MutationTarget.BODY to "body shell barrel cavhz cavmix q res resmix resq bridge mod1 mod2 harm2 sub comb parts frm duty bell pos stiff",
        MutationTarget.ATTACK to "attack atk punch click hard slap sweep bend pdec bms glide glms accent spread",
        MutationTarget.TAIL to "decay ndec damp bloom",
        MutationTarget.TEXTURE to "noise wire grit buzz rattle beads snappy micro lfsr ring op4 fb stretch ombak syahi rad mdep color",
        MutationTarget.COLOR to "tone drive tilt bright fenv"
    ).mapValues { it.value.split(' ').toSet() }

    private fun matches(spec: SynthKnobSpec, target: MutationTarget): Boolean =
        spec.id.substringAfterLast('.') in groups[target].orEmpty()

    fun targets(pad: KitPad, history: Boolean): List<MutationTarget> {
        if (pad.vintageDrumPatch != null || !SynthKnobBank.supportsPad(pad)) return listOf(MutationTarget.ALL)
        val specs = SynthKnobBank.knobsForPad(pad)
        return MutationTarget.entries.filter { target ->
            when (target) {
                MutationTarget.ALL -> true
                MutationTarget.MORPH, MutationTarget.RESTORE -> history
                else -> specs.any { matches(it, target) }
            }
        }
    }

    fun edit(pad: KitPad, target: MutationTarget, intensity: Int, rng: Random, original: KitPad?): KitPad? {
        if (pad.vintageDrumPatch != null || target == MutationTarget.ALL) return null
        if (target == MutationTarget.RESTORE) return original?.deepCopyAudio()
        val morph = target == MutationTarget.MORPH
        val specs = SynthKnobBank.knobsForPad(pad)
        if (morph && (original == null || original.voice != pad.voice ||
                original.drumPatch?.rhythmModel != pad.drumPatch?.rhythmModel ||
                SynthKnobBank.knobsForPad(original) != specs)) return null
        val amount = intensity.coerceIn(1, 3)
        var result = pad
        for (spec in specs) {
            if (!morph && !matches(spec, target)) continue
            val current = SynthKnobBank.readNormalized(pad, spec)
            val next = if (morph) {
                val reference = SynthKnobBank.readNormalized(requireNotNull(original), spec)
                current + (reference - current) * (.25f * amount)
            } else {
                val distance = maxOf((.035f + rng.nextFloat() * .055f) * amount,
                    if (spec.isInt) 1f / (spec.max - spec.min).coerceAtLeast(1f) else 0f)
                val step = if (rng.nextBoolean()) distance else -distance
                if (current + step in 0f..1f) current + step else current - step
            }
            if (kotlin.math.abs(current - next) > .00001f)
                result = SynthKnobBank.applyNormalized(result, spec.id, next.coerceIn(0f, 1f))
        }
        if (specs.none { SynthKnobBank.readNormalized(result, it) != SynthKnobBank.readNormalized(pad, it) }) return null
        return result.copy(pcm = ShortArray(0), stereoPcm = null, preserveRenderedAudio = false)
    }
}
