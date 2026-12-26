package com.dedanche.sp404companion.core.audio

import kotlin.random.Random

/** Resolve the room and materials once per roll. Only the resulting patch is persisted.
 * No global EQ, clipping detector, post-render mutation or extra synthesis pass. */
internal class HybridFamily(shellSeed: Int, private val plateSeed: Int, bpm: Int, private val style: HybridVoicing) {
    private val beatMs = 60000f / bpm.coerceIn(40, 300)
    private val shell = Random(shellSeed xor 0x544f4d).nextFloat() - .5f
    private val alloy = Random(plateSeed xor 0x42525a).nextFloat() - .5f
    private val damping = Random(shellSeed xor plateSeed).nextFloat() - .5f

    fun voice(input: HybridDrumPatch, slot: Int): HybridDrumPatch {
        val p = if (style == HybridVoicing.BOOM) input.boom(slot) else input
        val metal = p.voice == DrumVoice.CYMBAL || p.voice == DrumVoice.CLOSED_HAT || p.voice == DrumVoice.OPEN_HAT
        val skin = p.voice == DrumVoice.TOM || p.voice == DrumVoice.SNARE || p.voice == DrumVoice.KICK
        // Preserve the deliberately driven and clocked voices' envelopes and transient balance.
        if (style.drive >= 2.0 || style == HybridVoicing.DUST) return p
        val color = if (metal) alloy else shell
        val contact = when (p.voice) {
            DrumVoice.KICK -> 1.05f
            DrumVoice.RIMSHOT -> 1.09f
            DrumVoice.SNARE -> if (slot == 10) .95f else 1.04f
            DrumVoice.CLAP -> .94f
            else -> if (metal) .94f else 1f
        }
        // Keep the stick short while allowing the membrane and metal to ring independently.
        val decay = p.decayMs * (1f + damping * .10f)
        val wire = when {
            p.voice == DrumVoice.SNARE -> .92f
            p.voice == DrumVoice.KICK -> .90f
            p.voice == DrumVoice.CLOSED_HAT && p.stroke == 2 -> .84f
            metal -> 1f + .06f * alloy
            else -> 1f
        }
        return p.copy(
            familySeed = if (metal) plateSeed else p.familySeed,
            toneHz = p.toneHz * (1f + color * .115f),
            attackMix = p.attackMix * contact,
            modalQ = if (style == HybridVoicing.BOOM) p.modalQ else p.modalQ * (1f + color * .13f),
            combMix = p.combMix * (1f + color * .12f),
            fmDecayMs = if (skin) p.fmDecayMs * .91f else p.fmDecayMs,
            decayMs = decay, noiseDecayRatio = p.noiseDecayRatio * wire,
            microDelayMs = if (p.voice == DrumVoice.CLAP) p.microDelayMs * (1f + .25f * shell) else p.microDelayMs
        ).validated()
    }

    // Measured on 1,179 usable one-shots. Keep the two kicks and the ghost distinct.
    private fun HybridDrumPatch.boom(slot: Int): HybridDrumPatch = when (voice) {
        DrumVoice.KICK -> copy(decayMs = minOf(decayMs * if (slot == 0) 1.27f else 1.07f, beatMs * .104f))
        DrumVoice.SNARE -> copy(
            decayMs = minOf(decayMs * if (slot == 10) 1f else 1.12f, beatMs * .095f),
            bodyMix = bodyMix * .84f, attackMix = attackMix * 1.08f,
            noiseMix = noiseMix * 1.16f, toneHz = toneHz * .87f, filterQ = filterQ * 1.18f)
        DrumVoice.CLAP -> copy(stroke = 2, decayMs = minOf(decayMs * 1.28f, beatMs * .11f),
            toneHz = toneHz * .77f, filterQ = filterQ * 1.14f)
        DrumVoice.CLOSED_HAT -> copy(decayMs = minOf(decayMs * 1.13f, beatMs * .095f), toneHz = toneHz * 1.09f)
        DrumVoice.OPEN_HAT -> copy(toneHz = toneHz * 1.15f)
        DrumVoice.RIMSHOT -> copy(decayMs = minOf(decayMs * 1.32f, beatMs * .08f), bodyMix = bodyMix * 1.13f)
        DrumVoice.TOM -> copy(decayMs = minOf(decayMs * 1.72f, beatMs * .245f * if (slot == 9) .74f else 1f),
            noiseMix = noiseMix * 1.24f, attackMix = attackMix * 1.08f, pitchEnvSemis = pitchEnvSemis * .84f)
        DrumVoice.CYMBAL -> copy(decayMs = minOf(decayMs * 1.5f, beatMs * .53f),
            attackMix = attackMix * .76f, noiseDecayRatio = noiseDecayRatio * 1.06f)
        else -> this
    }
}
