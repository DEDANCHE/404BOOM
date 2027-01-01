package com.dedanche.sp404companion.core.audio

import kotlin.math.sqrt

/** Relative voicings around the measured family medians, not absolute material constants. */
enum class MalletMaterial(
    val instrument: MalletInstrument, val label: String,
    val hardness: Float, val sustain: Float, val loss: Float, val cavity: Float, val friction: Float
) {
    HONDURAS(MalletInstrument.MARIMBA, "HONDURAS", 0f, 1f, 0f, 1f, .8f),
    PADAUK(MalletInstrument.MARIMBA, "PADAUK", .055f, .87f, .05f, .96f, 1.15f),
    SYNTHETIC(MalletInstrument.MARIMBA, "SYNTH", .095f, 1.07f, -.06f, .89f, .52f),
    ROSEWOOD(MalletInstrument.XYLOPHONE, "ROSEWOOD", 0f, 1f, 0f, 1f, 1f),
    KELON(MalletInstrument.XYLOPHONE, "KELON", .04f, 1.16f, -.05f, .92f, .60f),
    EBONY(MalletInstrument.XYLOPHONE, "EBONY", .065f, .82f, .035f, 1.05f, 1.22f),
    HARDWOOD(MalletInstrument.BALAFON, "HARDWOOD", .055f, .91f, .04f, .86f, .85f),
    GOURD(MalletInstrument.BALAFON, "GOURD", -.05f, 1.08f, .06f, 1.22f, 1.03f),
    MIRLITON(MalletInstrument.BALAFON, "MEMBRANE", 0f, 1f, 0f, 1f, 1.32f),
    STEEL_PLATE(MalletInstrument.CELESTA, "STEEL", 0f, 1f, 0f, 1f, .75f),
    OLD_FELT(MalletInstrument.CELESTA, "OLD FELT", -.09f, .92f, .10f, 1.08f, 1.45f),
    STEEL_TINE(MalletInstrument.KALIMBA, "STEEL", 0f, 1f, 0f, 1f, .88f),
    WORN_TINE(MalletInstrument.KALIMBA, "WORN", -.045f, .82f, .08f, 1.08f, 1.65f),
    TEMPERED(MalletInstrument.MUSIC_BOX, "TEMPERED", 0f, 1f, 0f, 1f, .85f),
    OLD_COMB(MalletInstrument.MUSIC_BOX, "OLD COMB", -.05f, .87f, .075f, 1.12f, 1.55f),
    ALUMINUM(MalletInstrument.VIBRAPHONE, "ALUMINUM", 0f, 1f, 0f, 1f, .72f),
    OLD_ALLOY(MalletInstrument.VIBRAPHONE, "OLD ALLOY", -.055f, .93f, .055f, 1.12f, 1.28f),
    NITRIDED(MalletInstrument.HANDPAN, "NITRIDED", 0f, 1f, 0f, 1f, .85f),
    STAINLESS(MalletInstrument.HANDPAN, "STAINLESS", .04f, 1.18f, -.06f, 1.06f, .62f);

    fun next(): MalletMaterial {
        for (i in 1..entries.size) {
            val candidate = entries[(ordinal + i) % entries.size]
            if (candidate.instrument == instrument) return candidate
        }
        return this
    }

    companion object {
        fun standard(instrument: MalletInstrument) = when (instrument) {
            MalletInstrument.BALAFON -> MIRLITON
            else -> entries.first { it.instrument == instrument }
        }

        fun forStyle(style: MalletGenre, instrument: MalletInstrument) = when (style) {
            MalletGenre.LOFI_DUSTY_MARIMBA -> PADAUK
            MalletGenre.JAZZ_RAGTIME_XYLO -> EBONY
            MalletGenre.GHANAIAN_GYIL -> GOURD
            MalletGenre.CHOPI_TIMBILA -> HARDWOOD
            MalletGenre.CEL_VINTAGE -> OLD_FELT
            MalletGenre.KAL_MBIRA -> WORN_TINE
            MalletGenre.MUB_ANTIQUE, MalletGenre.MUB_BROKEN -> OLD_COMB
            MalletGenre.VIB_JAZZ -> OLD_ALLOY
            MalletGenre.HNP_CELTIC, MalletGenre.HNP_AMBIENT -> STAINLESS
            else -> standard(instrument)
        }
    }
}

/** Render-only transformation. Repeated edits never bake the material into the source patch. */
internal fun MalletBarPatch.response(velocity: Int): MalletBarPatch {
    val energy = velocity.coerceIn(1, 127) / 127f
    val m = material
    // Balafon has a higher crest and a shorter body than vibraphone in the extra bank.
    val contactLoss = when (instrument) {
        MalletInstrument.MARIMBA -> .035f
        MalletInstrument.BALAFON -> .085f
        MalletInstrument.XYLOPHONE -> .045f
        MalletInstrument.VIBRAPHONE -> .018f
        else -> 0f
    } * (1f - energy) * (1f - malletHardness.coerceIn(0f, 1f))
    val leak = (.016f * sqrt(fundamentalHz / 440f) + .018f * m.friction) * (1f + contactLoss)
    val membrane = when (m) {
        MalletMaterial.HARDWOOD -> .38f
        MalletMaterial.GOURD -> .70f
        else -> 1f
    }
    return copy(
        malletHardness = (malletHardness + m.hardness -
            (1f - energy) * (if (instrument.usesWoodDecay()) .062f else .038f)).coerceIn(.05f, 1f),
        woodDamping = (woodDamping + m.loss + .065f * (1f - energy)).coerceIn(.08f, .95f),
        toneHz = (toneHz * (1f - m.loss) * (.86f + .14f * energy)).coerceIn(900f, 18000f),
        decayMs = (decayMs * m.sustain * (if (instrument == MalletInstrument.MARIMBA) 1f - .04f * (1f - energy) else 1f)).coerceIn(24f, if (instrument.usesWoodDecay()) 5500f / WOOD_T60_FACTOR else 4000f),
        resonatorQ = (resonatorQ * m.cavity / (1f + leak * resonatorQ)).coerceIn(1.5f, 12f),
        resonatorMix = (resonatorMix * m.cavity * (.80f + .20f * energy - contactLoss)).coerceIn(0f, 1f),
        buzzAmount = buzzAmount * membrane
    )
}
