package com.dedanche.sp404companion.core.audio

import kotlin.random.Random

/** Resolve the room and materials once per roll. Only the resulting patch is persisted.
 * No global EQ, clipping detector, post-render mutation or extra synthesis pass. */
internal class HybridFamily(shellSeed: Int, private val plateSeed: Int, bpm: Int, private val style: HybridVoicing) {
    private val beatMs = 60000f / bpm.coerceIn(40, 300)
    private val shell = Random(shellSeed xor 0x544f4d).nextFloat() - .5f
    private val alloy = Random(plateSeed xor 0x42525a).nextFloat() - .5f
    private val damping = Random(shellSeed xor plateSeed).nextFloat() - .5f

    // Median energy in the first 10 ms (%), docs/hyb-reference-medians.csv.
    // Brazilian one-shots and the two remaining proxies are documented in docs/hyb-calibration.md.
    private class Front(val kick: Float, val snare: Float, val closed: Float, val open: Float)
    private val front = when (style.genre) {
        HybridDrumGenre.BOOM_BAP_NY -> Front(7f, 22f, 24.3f, 9.1f)
        HybridDrumGenre.SP1200_GRIME -> Front(13.9f, 30.1f, 53.8f, 7.1f)
        HybridDrumGenre.DUSTY_LOFI -> Front(8.1f, 34.8f, 37.8f, 4.7f)
        HybridDrumGenre.JAZZ_HOP -> Front(4.5f, 18.5f, 40.3f, 6.6f)
        HybridDrumGenre.UK_GARAGE -> Front(3.3f, 25.7f, 38.7f, 12.9f)
        HybridDrumGenre.JUNGLE_BREAK -> Front(10.9f, 24.4f, 26.2f, 8.1f)
        HybridDrumGenre.DUB_TECHNO -> Front(4.1f, 34.7f, 53.4f, 6.3f)
        HybridDrumGenre.INDUSTRIAL_EBM -> Front(9.3f, 31.6f, 37.2f, 13.6f)
        HybridDrumGenre.ELECTRO_DETROIT -> Front(6.5f, 34.8f, 42f, 13.5f)
        HybridDrumGenre.IDM_GLITCH -> Front(11.2f, 17.2f, 35.6f, 5.3f)
        HybridDrumGenre.AMAPIANO_SHATTA -> Front(10.1f, 36.9f, 38.2f, 7f)
        HybridDrumGenre.TRAP_PHONK -> Front(10.7f, 38.1f, 39.6f, 6.6f)
        HybridDrumGenre.HOODTRAP_JERSEY -> Front(10.5f, 29.2f, 65.4f, 8f)
        HybridDrumGenre.DRILL -> Front(11f, 28.8f, 65.7f, 9.4f)
        HybridDrumGenre.NEO_SOUL -> Front(10.8f, 29f, 31.6f, 5.4f)
        HybridDrumGenre.BIG_BEAT -> Front(9.8f, 26.3f, 37f, 10.4f)
        // Bank medians carry equal weight even when one pack contains hundreds of kicks.
        HybridDrumGenre.BAILE_FUNK -> Front(7.16f, 23.22f, 50.14f, 12.32f)
        // For BD/SD, blend 25% of the measured DRUMS proxies with the style estimate.
        HybridDrumGenre.SHATTA_BOUYON -> Front(9.365f, 30.73f, 45f, 7.25f)
        HybridDrumGenre.PLUGGNB_RAGE -> Front(9.965f, 33.04f, 52.5f, 7.3f)
        else -> null
    }

    private fun contactBalance(p: HybridDrumPatch): HybridDrumPatch {
        val ref = front ?: return p
        val ratio = when (p.voice) {
            DrumVoice.KICK -> ref.kick / 9f
            DrumVoice.SNARE -> ref.snare / 30f
            DrumVoice.CLOSED_HAT -> ref.closed / 40f
            DrumVoice.OPEN_HAT -> ref.open / 8f
            else -> return p
        }
        // The measured fraction is a direction, not a linear gain target.
        val amount = if (style.drive >= 2.0 || style == HybridVoicing.DUST) .045f else .09f
        val delta = (ratio - 1f).coerceIn(-.65f, .65f) * amount
        return p.copy(attackMix = (p.attackMix * (1f + delta)).coerceIn(0f, 1f))
    }

    fun voice(input: HybridDrumPatch, slot: Int): HybridDrumPatch {
        val p = contactBalance(if (style == HybridVoicing.BOOM) input.boom(slot) else input)
        val metal = p.voice == DrumVoice.CYMBAL || p.voice == DrumVoice.CLOSED_HAT || p.voice == DrumVoice.OPEN_HAT
        // One attack balance per kit. Keep paired metal and both toms correlated.
        val pressure = when (p.voice) {
            DrumVoice.KICK -> shell * .12f
            DrumVoice.SNARE -> if (slot == 10) -.08f else -shell * .10f
            DrumVoice.TOM -> shell * .14f
            DrumVoice.CLAP -> -shell * .08f
            else -> if (metal) alloy * .10f else 0f
        }
        val skin = p.voice == DrumVoice.TOM || p.voice == DrumVoice.SNARE || p.voice == DrumVoice.KICK
        // No additional envelope or spectral changes on driven and clocked voices.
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
        // Scale the spread of measured T95 values, not the envelope itself.
        val spread = if (style != HybridVoicing.BOOM) .10f else when (p.voice) {
            DrumVoice.KICK -> .11f
            DrumVoice.SNARE -> .10f
            DrumVoice.CLAP -> .14f
            DrumVoice.CLOSED_HAT -> .13f
            DrumVoice.OPEN_HAT -> .12f
            DrumVoice.RIMSHOT -> .15f
            DrumVoice.TOM -> .18f
            DrumVoice.CYMBAL -> .20f
            else -> .10f
        }
        val varied = p.decayMs * (1f + damping * spread)
        // BOOMBAP first-channel energy remaining after 120 ms: BD 1.05%,
        // SD .45%, CH .03%. Soften the upper range only, leaving long metal intact.
        val knee = if (style != HybridVoicing.BOOM) null else when (p.voice) {
            DrumVoice.KICK -> if (slot == 0) 52f else 42f
            DrumVoice.SNARE -> if (slot == 10) 31f else 44f
            DrumVoice.CLOSED_HAT -> 30f
            else -> null
        }
        val decay = if (knee == null || varied <= knee) varied else knee + .35f * (varied - knee)
        val wire = when {
            p.voice == DrumVoice.SNARE -> .92f
            p.voice == DrumVoice.KICK -> .90f
            p.voice == DrumVoice.CLOSED_HAT && p.stroke == 2 -> .84f
            metal -> 1f + .06f * alloy
            else -> 1f
        }
        return p.copy(
            familySeed = if (metal) plateSeed else p.familySeed,
            toneHz = p.toneHz * (1f + color * .115f) * if (style != HybridVoicing.BOOM) 1f else when (p.voice) {
                // Initial 45 ms above 5 kHz in BOOMBAP: CH 67%, OH 70%, cymbal 45%.
                DrumVoice.CLOSED_HAT -> 1.012f
                DrumVoice.OPEN_HAT -> 1.025f
                DrumVoice.CYMBAL -> .955f
                else -> 1f
            },
            attackMix = p.attackMix * contact * (1f + pressure),
            modalQ = if (style == HybridVoicing.BOOM) p.modalQ else p.modalQ * (1f + color * .13f),
            combMix = p.combMix * (1f + color * .12f) * if (metal && p.stroke != 1) .92f else 1f,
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
            bodyMix = bodyMix * .87f, attackMix = attackMix * .98f,
            noiseMix = noiseMix * 1.18f, toneHz = toneHz * .93f, filterQ = filterQ * 1.18f)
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
