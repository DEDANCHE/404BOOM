package com.dedanche.sp404companion.core.audio

import kotlin.random.Random

/** Generation only. A partial roll must consume exactly the same draws as a full bank. */
internal object ChipKitVoicing {
    // Measured first-channel T95 landmarks, in ms. These are not register durations.
    private fun anchor(p: ChipDrumPatch, slot: Int): Float? {
        val sid = p.sid6581 || p.sid8580
        return when (p.voice) {
            DrumVoice.KICK -> 94.94f
            DrumVoice.SNARE -> if (sid) 95.46f else 88.37f
            DrumVoice.CLOSED_HAT -> if (sid && slot == 4) 14.31f else 50.05f
            DrumVoice.OPEN_HAT -> if (sid) 71.5f else null
            DrumVoice.TOM -> if (sid) 30.18f else null
            else -> null
        }
    }

    fun prepare(genre: ChipDrumGenre, pads: List<KitPad>, random: Random): List<KitPad> {
        // The original NTSC kit supplies the reference register programs for
        // all NES renderer versions. Styled NES kits still receive voicing.
        if (genre == ChipDrumGenre.NES_NTSC) return pads
        val family = requireNotNull(genre.registerFamily)
        val style = requireNotNull(genre.registerStyle)
        // Conservative blend weights by envelope architecture, not purported capture data.
        val weight = when (family) {
            ChipDrumGenre.SID_6581_PAL, ChipDrumGenre.SID_8580_PAL -> .18f
            ChipDrumGenre.NES_NTSC, ChipDrumGenre.NES_VRC6, ChipDrumGenre.NES_VRC7,
            ChipDrumGenre.NES_MMC5, ChipDrumGenre.NES_N163, ChipDrumGenre.NES_SUNSOFT_5B -> .12f
            ChipDrumGenre.GAMEBOY_DMG, ChipDrumGenre.MEGA_DRIVE_PSG,
            ChipDrumGenre.AY_3_8910, ChipDrumGenre.SAA1099 -> .14f
            ChipDrumGenre.HUC6280, ChipDrumGenre.AMIGA_PAULA, ChipDrumGenre.ATARI_POKEY_NTSC -> .09f
            else -> error("Unknown CHP family $family")
        }
        val sustain = when (style) {
            RegisterChipStyle.CHIP_BREAK -> .83f
            RegisterChipStyle.LSDJ_ELECTRO -> .90f
            RegisterChipStyle.ARCADE -> .86f
            RegisterChipStyle.SHMUP_OST -> .94f
            RegisterChipStyle.BRAZIL_PHONK -> .91f
            RegisterChipStyle.DANCEHALL -> .96f
            RegisterChipStyle.BOOM_BAP -> .89f
            RegisterChipStyle.ELECTRO_FUNK -> .97f
            RegisterChipStyle.ELECTRO_SYNTH -> 1.12f
            RegisterChipStyle.DEMOSCENE -> 1.06f
            RegisterChipStyle.INDUSTRIAL_EBM -> 1.09f
            RegisterChipStyle.TRAP -> 1.15f
            RegisterChipStyle.PHONK -> 1.08f
            RegisterChipStyle.ORIGINAL -> 1f
        }
        val shared = random.nextDouble(.977, 1.023).toFloat()
        val result = ArrayList<KitPad>(pads.size)
        for (pad in pads) {
            val p = requireNotNull(pad.chipPatch)
            val target = anchor(p, pad.padIndex)
            val correction = if (target == null) 1f else
                1f + weight * (target / p.decayMs - 1f).coerceIn(-.65f, .65f)
            val variation = random.nextDouble(-1.0, 1.0).toFloat()
            val hat = p.voice == DrumVoice.CLOSED_HAT || p.voice == DrumVoice.OPEN_HAT
            val noise = p.waveform.isNoiseOnly || p.hasRegisterNoiseBlend
            val pitchTime = when {
                p.voice == DrumVoice.KICK && p.waveform == ChipWaveform.TRIANGLE_4BIT -> 1.06f
                p.voice == DrumVoice.KICK && p.waveform == ChipWaveform.PULSE_50 -> .91f
                p.voice == DrumVoice.TOM -> shared
                else -> 1f
            }
            // Correlate the envelope of paired register hats, leaving oscillator clocks alone.
            val stroke = if (hat) .72f * variation + .28f * ((shared - 1f) / .023f) else variation
            val duration = p.decayMs * correction * shared * (1f + stroke * if (hat) .08f else .045f)
            val scale = if (hat && sustain > 1f) 1f / sustain else sustain
            val draft = p.copy(
                decayMs = duration * scale,
                pitchDecayMs = if (p.pitchSweepSemi == 0f) p.pitchDecayMs else p.pitchDecayMs * pitchTime * (1f + variation * .08f),
                noiseMix = if (p.hasRegisterNoiseBlend) p.noiseMix + variation * .045f else p.noiseMix,
                lfsrRateHz = if (noise && !p.pokeyXor) p.lfsrRateHz * (1f - .08f * variation) else p.lfsrRateHz,
                transientPunch = p.transientPunch + (1f - sustain) * .32f + variation * .035f
            ).validated()
            // Separate near-unison variants without retuning the kit or changing mute groups.
            val twin = result.any { previous ->
                val q = requireNotNull(previous.chipPatch)
                q.voice == draft.voice && q.waveform == draft.waveform &&
                    (draft.waveform.isNoiseOnly || q.baseHz / draft.baseHz in .985f..1.015f) &&
                    q.decayMs / draft.decayMs in .94f..1.06f
            }
            val patch = if (!twin) draft else {
                // Use opposite clock steps only on styled noise variants, never on XOR programs.
                val rate = if (style != RegisterChipStyle.ORIGINAL && noise && !draft.pokeyXor)
                    draft.lfsrRateHz * (if (variation < 0f) 1.09f else .91f) else draft.lfsrRateHz
                draft.copy(lfsrRateHz = rate,
                    decayMs = draft.decayMs * if (draft.decayMs < 950f) 1.19f else .84f
                ).validated()
            }
            result.add(pad.copy(chipPatch = patch))
        }
        return result
    }
}
