package com.dedanche.sp404companion.core.audio

import kotlin.random.Random

/** Only edit parameters exposed by the current voice. Keep its excitation seed and tuning. */
enum class MutationTarget { ALL, BODY, ATTACK, TAIL, TEXTURE, COLOR, MORPH, RESTORE, NOISE, MATERIAL, GESTURE, ART }

object PadMutation {
    private val groups = mapOf(
        MutationTarget.BODY to "body shell barrel cavhz cavmix q res resmix resq bridge mod1 mod2 harm2 sub comb parts frm duty bell pos stiff",
        MutationTarget.ATTACK to "attack atk punch click hard slap sweep bend pdec bms glide glms accent spread strum",
        MutationTarget.TAIL to "decay ndec damp bloom",
        MutationTarget.TEXTURE to "noise wire grit buzz rattle beads snappy micro lfsr ring op4 fb stretch ombak syahi rad mdep color",
        MutationTarget.MATERIAL to "shell barrel cavmix resmix resq bridge stiff stretch odev odd harm2 ombak syahi buzz comb",
        MutationTarget.GESTURE to "attack atk punch click hard slap pos accent spread beads bend sweep rad snappy strum",
        MutationTarget.NOISE to "noise wire buzz rattle beads snappy lfsr ndec",
        MutationTarget.COLOR to "tone drive tilt bright brgt fenv"
    ).mapValues { it.value.split(' ').toSet() }

    private val soundControls = groups.values.flatten().toSet()

    private fun strokeCount(p: HybridDrumPatch): Int = when {
        p.voice != DrumVoice.TOM -> p.strokes.size
        p.stroke == 3 -> 0 // The tuned log drum has its own pitch and body.
        else -> minOf(3, p.strokes.size)
    }

    private fun changeArt(pad: KitPad, rng: Random): KitPad? {
        val hybrid = pad.hybridPatch
        if (hybrid != null) {
            val n = strokeCount(hybrid)
            if (n < 2) return null
            return pad.copy(hybridPatch = hybrid.copy(stroke = (hybrid.stroke.coerceAtLeast(0) + rng.nextInt(1, n)) % n))
        }
        val skank = pad.skankPatch
        if (skank != null) {
            val choices = ReggaeSkankArticulation.entries.filterNot { it == skank.articulation }
            val nextArt = choices.random(rng)
            val nextPatch = skank.copy(
                articulation = nextArt,
                upstroke = nextArt != ReggaeSkankArticulation.DOWN
            ).validated()
            return pad.copy(name = nextPatch.formattedName(), skankPatch = nextPatch)
        }
        if (pad.drumPatch?.rhythmModel == VaRhythmModel.TR606) return null
        val choices = pad.voice?.articulations()?.filterNot { it == pad.articulation }.orEmpty()
        if (choices.isEmpty()) return null
        val art = choices.random(rng)
        return pad.copy(
            drumPatch = pad.drumPatch?.copy(articulation = art),
            fmPatch = pad.fmPatch?.copy(articulation = art)?.validated(),
            chipPatch = pad.chipPatch?.copy(articulation = art),
            modalPatch = pad.modalPatch?.copy(articulation = art),
            additivePatch = pad.additivePatch?.copy(articulation = art)
        )
    }

    private fun matches(spec: SynthKnobSpec, target: MutationTarget): Boolean =
        spec.id.substringAfterLast('.') in groups[target].orEmpty()

    fun targets(pad: KitPad, history: Boolean): List<MutationTarget> {
        if (pad.vintageDrumPatch != null || !SynthKnobBank.supportsPad(pad)) return listOf(MutationTarget.ALL)
        val specs = SynthKnobBank.knobsForPad(pad)
        return MutationTarget.entries.filter { target ->
            when (target) {
                MutationTarget.ALL -> true
                MutationTarget.ART -> when {
                    pad.hybridPatch != null -> strokeCount(pad.hybridPatch) > 1
                    pad.skankPatch != null -> true
                    pad.drumPatch?.rhythmModel == VaRhythmModel.TR606 -> false
                    else -> (pad.voice?.articulations()?.size ?: 0) > 1
                }
                MutationTarget.MORPH, MutationTarget.RESTORE -> history
                else -> specs.any { matches(it, target) }
            }
        }
    }

    fun edit(pad: KitPad, target: MutationTarget, intensity: Int, rng: Random, original: KitPad?, locked: Set<String> = emptySet(), percent: Int? = null): KitPad? {
        if (pad.vintageDrumPatch != null || (target == MutationTarget.ALL && locked.isEmpty())) return null
        if (target == MutationTarget.RESTORE) return original?.deepCopyAudio()
        if (target == MutationTarget.ART) return changeArt(pad, rng)?.let { changed ->
            changed.copy(
                pcm = ShortArray(0),
                stereoPcm = changed.stereoPcm?.let { ShortArray(0) },
                preserveRenderedAudio = false
            )
        }
        val morph = target == MutationTarget.MORPH
        val specs = SynthKnobBank.knobsForPad(pad)
        val anchor = original?.takeIf { it.voice == pad.voice &&
            it.drumPatch?.rhythmModel == pad.drumPatch?.rhythmModel &&
            SynthKnobBank.knobsForPad(it) == specs }
        if (morph && anchor == null) return null
        val amount = intensity.coerceIn(1, 3)
        // Use one gesture direction for envelope controls and preserve material identity.
        val direction = if (morph || rng.nextBoolean()) 1f else -1f
        val fraction = percent?.coerceIn(1, 100)?.div(100f)
        val depth = fraction?.let { .21f * it } ?: when (amount) { 1 -> .045f; 2 -> .115f; else -> .21f }
        var result = pad
        for (spec in specs) {
            if (spec.id in locked) continue
            if (target == MutationTarget.ALL) {
                if (spec.id.substringAfterLast('.') !in soundControls) continue
            } else if (!morph && !matches(spec, target)) continue
            val current = SynthKnobBank.readNormalized(pad, spec)
            val next = if (morph) {
                val reference = SynthKnobBank.readNormalized(requireNotNull(original), spec)
                val delta = reference - current
                val blend = fraction ?: when (amount) { 1 -> .20f; 2 -> .50f; else -> .80f }
                // Reach adjacent discrete choices instead of rounding back to the same knob.
                val minStep = if (spec.isInt) 1f / (spec.max - spec.min).coerceAtLeast(1f) else 0f
                val move = minOf(kotlin.math.abs(delta), maxOf(minStep, kotlin.math.abs(delta) * blend))
                if (delta < 0f) current - move else current + move
            } else {
                val id = spec.id.substringAfterLast('.')
                val sensitivity = when (id) {
                    "drive", "fb", "q", "resq", "grit", "res" -> .65f
                    "mod1", "mod2", "op4", "fenv" -> if (pad.fmPatch != null) .60f else 1f
                    "decay", "ndec", "damp" -> when (pad.voice) {
                        DrumVoice.KICK, DrumVoice.SNARE, DrumVoice.CLOSED_HAT -> .58f
                        DrumVoice.TOM, DrumVoice.RIMSHOT -> .70f
                        else -> .80f
                    }
                    "sweep", "bend", "pdec" -> if (pad.voice == DrumVoice.TOM) .68f else .85f
                    else -> 1f
                }
                val quantum = if (spec.isInt) 1f / (spec.max - spec.min).coerceAtLeast(1f) else 0f
                val distance = maxOf(depth * sensitivity * (.78f + .44f * rng.nextFloat()), quantum)
                val sign = when {
                    target == MutationTarget.TAIL && id == "damp" -> -direction
                    target == MutationTarget.TAIL || target == MutationTarget.ATTACK -> direction
                    rng.nextBoolean() -> 1f
                    else -> -1f
                }
                val step = distance * sign
                // Keep targeted edits near the A/B reference. A manual adjustment beyond
                // the corridor may move inward but never jumps back to the boundary.
                val center = SynthKnobBank.readNormalized(anchor ?: pad, spec)
                val radius = maxOf(quantum, .32f * sensitivity)
                val low = minOf(current, center - radius).coerceAtLeast(0f)
                val high = maxOf(current, center + radius).coerceAtMost(1f)
                val proposed = current + step
                if (proposed in low..high) proposed else (current - step).coerceIn(low, high)
            }
            if (kotlin.math.abs(current - next) > .00001f)
                result = SynthKnobBank.applyNormalized(result, spec.id, next.coerceIn(0f, 1f), coupleDependent = ("va.ndec" !in locked))
        }
        // Some controls are coupled. Reject a change that moved a protected value.
        if (specs.any { it.id in locked && kotlin.math.abs(SynthKnobBank.readNormalized(result, it) - SynthKnobBank.readNormalized(pad, it)) > 1e-6f }) return null
        if (specs.none { SynthKnobBank.readNormalized(result, it) != SynthKnobBank.readNormalized(pad, it) }) return null
        // If only fmPatch was mutated, SynthKnobBank already cleared stereoPcm to null.
        val clearedStereo = if (pad.fmPatch != null) null else pad.stereoPcm?.let { ShortArray(0) }
        return result.copy(
            pcm = ShortArray(0),
            stereoPcm = clearedStereo,
            preserveRenderedAudio = false
        )
    }
}
