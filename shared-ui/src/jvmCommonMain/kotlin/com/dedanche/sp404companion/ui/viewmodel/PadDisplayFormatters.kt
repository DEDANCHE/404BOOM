package com.dedanche.sp404companion.ui.viewmodel

import com.dedanche.sp404companion.core.audio.*
import java.util.Locale
import kotlin.math.roundToInt

fun MusicalScale.shortAsciiLabel(): String = when (this) {
    MusicalScale.NATURAL_MINOR -> "NAT MINOR"
    MusicalScale.MINOR_PENTATONIC -> "PENTATONIC"
    MusicalScale.HARMONIC_MINOR -> "HARM MINOR"
    MusicalScale.PHRYGIAN -> "PHRYGIAN"
    MusicalScale.DORIAN -> "DORIAN"
    MusicalScale.BLUES_MINOR -> "MIN BLUES"
    MusicalScale.HIRAJOSHI -> "HIRAJOSHI"
    MusicalScale.MAJOR -> "MAJOR"
    MusicalScale.CHROMATIC -> "CHROMATIC"
}

fun KitPad.telemetrySummary(): String {
    val drumPatch = drumPatch
    val sub808Patch = sub808Patch
    val fmPatch = fmPatch
    val modalPatch = modalPatch
    val hybridPatch = hybridPatch
    val chipPatch = chipPatch
    val additivePatch = additivePatch
    val percPatch = percPatch
    val membranePatch = membranePatch
    val africanPercPatch = africanPercPatch
    val asianPercPatch = asianPercPatch
    val malletPatch = malletPatch
    val skankPatch = skankPatch
    val sfxPatch = sfxPatch
    val arcadePatch = arcadePatch
    val glitchPatch = glitchPatch
    val vintageDrumPatch = vintageDrumPatch
    return when {
    drumPatch != null -> "%dHZ | %dMS | %.1fK | DRV %d%%".format(
        Locale.ROOT,
        drumPatch.pitchHz.roundToInt(),
        drumPatch.decayMs.roundToInt(),
        drumPatch.toneHz / 1000f,
        (drumPatch.drive * 100f).roundToInt()
    )
    sub808Patch != null -> "%s (%dHZ) | %dMS | DRV %d%%".format(
        Locale.ROOT,
        Sub808Synth.noteName(sub808Patch.rootNote),
        Sub808Synth.noteToHz(sub808Patch.rootNote, sub808Patch.tuneCents).roundToInt(),
        sub808Patch.decayMs.roundToInt(),
        (sub808Patch.drive * 100f).roundToInt()
    )
    fmPatch != null -> {
        val algTag = when (fmPatch.algorithm) {
            FmAlgorithm.SERIAL_3_2_1 -> "SER"
            FmAlgorithm.PARALLEL_23_1 -> "PAR"
            FmAlgorithm.DUAL_CARRIER_1_2 -> "DUAL"
            FmAlgorithm.Y_BRANCH_3_TO_12 -> "YBR"
            FmAlgorithm.RING_MOD_12_3 -> "RNG"
            FmAlgorithm.DUAL_STACK_43_21 -> "STK"
            FmAlgorithm.PARALLEL_4_CARRIER -> "ADD"
            FmAlgorithm.CROSS_FB_METAL -> "XFB"
        }
        val wfTag = when (if (fmPatch.refined) fmPatch.operatorShape(1).waveform else fmPatch.operatorWaveform) {
            FmOperatorWaveform.SINE -> "SIN"
            FmOperatorWaveform.HALF_SINE -> "HLF"
            FmOperatorWaveform.ABS_SINE -> "ABS"
            FmOperatorWaveform.FEEDBACK_SAW -> "SAW"
            FmOperatorWaveform.QUARTER_SINE -> "QTR"
            FmOperatorWaveform.DOUBLE_SINE -> "DBL"
            FmOperatorWaveform.FOLDED_SINE -> "FLD"
        }
        "%s/%s | %dHZ | %dMS | %.1fK".format(
            Locale.ROOT,
            algTag,
            wfTag,
            fmPatch.carrierHz.roundToInt(),
            fmPatch.decayMs.roundToInt(),
            fmPatch.toneHz / 1000f
        )
    }
    modalPatch != null -> {
        val geomTag = when (modalPatch.geometry) {
            ModalGeometry.MEMBRANE_CIRCULAR -> "MEM"
            ModalGeometry.BAR_MARIMBA -> "BAR"
            ModalGeometry.PLATE_METAL -> "PLT"
            ModalGeometry.TUBE_HOLLOW -> "TUB"
            ModalGeometry.BELL_BRONZE -> "BEL"
        }
        val excTag = when (modalPatch.exciter) {
            ModalExciter.MALLET_IMPULSE -> "MLT"
            ModalExciter.BRUSH_BURST -> "BRS"
            ModalExciter.PLUCK_WAVEGUIDE -> "WVG"
            ModalExciter.BOW_FRICTION -> "BOW"
        }
        "%s/%s | %dHZ | %dMS | %.1fK".format(
            Locale.ROOT,
            geomTag,
            excTag,
            modalPatch.fundamentalHz.roundToInt(),
            modalPatch.decayMs.roundToInt(),
            modalPatch.toneHz / 1000f
        )
    }
    hybridPatch != null -> {
        val bodyTag = when (hybridPatch.bodyMode) {
            HybridBodyMode.VA_SINE -> "SIN"
            HybridBodyMode.VA_TRI -> "TRI"
            HybridBodyMode.VA_SAW -> "SAW"
            HybridBodyMode.MODAL_COMB -> "MOD"
            HybridBodyMode.SUB_FOLD -> "FLD"
        }
        val trTag = when (hybridPatch.transientMode) {
            HybridTransientMode.FM_2OP -> "FM2"
            HybridTransientMode.HP_CLICK -> "CLK"
            HybridTransientMode.NOISE_SNAP -> "SNP"
            HybridTransientMode.CHIRP_ZAP -> "ZAP"
        }
        "%s/%s | %dHZ | %dMS | %.1fK".format(
            Locale.ROOT,
            bodyTag,
            trTag,
            hybridPatch.baseHz.roundToInt(),
            hybridPatch.decayMs.roundToInt(),
            hybridPatch.toneHz / 1000f
        )
    }
    chipPatch != null -> {
        val wfTag = chipWaveformTag(chipPatch)
        if (chipPatch.usesRegisterChip) {
            val chip = when {
                chipPatch.dmgApu -> "DMG"
                chipPatch.megaDrivePsg -> "MD PSG"
                chipPatch.sid6581 -> "SID PAL"
                chipPatch.sid8580 -> "SID 8580"
                chipPatch.saa1099 -> "SAA1099"
                chipPatch.amigaPaula -> "PAULA"
                chipPatch.pokeyProgramVersion != 0 -> "POKEY"
                chipPatch.nesExpansionProfile == NesExpansionProfile.VRC6 -> "VRC6"
                chipPatch.nesExpansionProfile == NesExpansionProfile.VRC7 -> "VRC7"
                chipPatch.nesExpansionProfile == NesExpansionProfile.MMC5 -> "MMC5"
                chipPatch.nesExpansionProfile == NesExpansionProfile.NAMCO_163 -> "N163"
                chipPatch.nesExpansionProfile == NesExpansionProfile.SUNSOFT_5B -> "S5B"
                chipPatch.ay38910 -> "AY-8910"
                chipPatch.huc6280 -> "HuC6280"
                else -> "NTSC"
            }
            "%s %s | %dHZ | %dMS".format(
                Locale.ROOT, wfTag, chip, chipPitchControlHz(chipPatch).roundToInt(),
                chipPatch.decayMs.roundToInt()
            )
        } else {
            val extra = when {
                chipPatch.sidNonlinearFilter -> " 6581"
                chipPatch.arpSemitones.size > 1 -> " ARP"
                else -> ""
            }
            "%s %dB%s | %dHZ | %dMS | %.1fK".format(
                Locale.ROOT,
                wfTag,
                chipPatch.bitDepth,
                extra,
                (if (chipPatch.waveform.isNoiseOnly) chipPatch.lfsrRateHz else chipPatch.baseHz).roundToInt(),
                chipPatch.decayMs.roundToInt(),
                chipPatch.toneHz / 1000f
            )
        }
    }
    additivePatch != null -> {
        val modeTag = when (additivePatch.spectralMode) {
            AdditiveSpectralMode.HARMONIC_ORGAN -> "ORG"
            AdditiveSpectralMode.ODD_HOLLOW_SQUARE -> "ODD"
            AdditiveSpectralMode.METALLIC_INHARMONIC -> "MET"
            AdditiveSpectralMode.FORMANT_RESONANT -> "FRM"
            AdditiveSpectralMode.COMB_PHASER -> "CMB"
            AdditiveSpectralMode.CLUSTER_STACK -> "CLS"
        }
        "%s | %dHZ | %dP | %.1fK | D%d%%".format(
            Locale.ROOT,
            modeTag,
            additivePatch.fundamentalHz.roundToInt(),
            additivePatch.partialCount,
            additivePatch.toneHz / 1000f,
            (additivePatch.drive * 100f).roundToInt()
        )
    }
    percPatch != null -> "%s %s | %dHZ | CAV %d%% | %.1fK".format(
        Locale.ROOT,
        percPatch.body.shortLabel.take(5),
        percPatch.articulation.shortLabel.take(4),
        percPatch.carrierHz.roundToInt(),
        (percPatch.cavityMix * 100f).roundToInt(),
        percPatch.toneHz / 1000f
    )
    membranePatch != null -> "%s | %dHZ | BLM %d%% | SHL %d%%".format(
        Locale.ROOT,
        membranePatch.role.name.take(5),
        membranePatch.fundamentalHz.roundToInt(),
        (membranePatch.tensionBloom * 100f).roundToInt(),
        (membranePatch.shellResonance * 100f).roundToInt()
    )
    africanPercPatch != null -> "%s | %.0fHZ | BUZ %d%% | %dMS".format(
        Locale.ROOT,
        africanPercPatch.voiceType.shortLabel,
        africanPercPatch.fundamentalHz,
        (africanPercPatch.buzzAmount * 100f).roundToInt(),
        africanPercPatch.decayMs.roundToInt()
    )
    asianPercPatch != null -> if (asianPercPatch.supportsOmbak) {
        "%s | %.0fHZ | OMB %.1f | %dMS".format(
            Locale.ROOT,
            asianPercPatch.voiceType.shortLabel,
            asianPercPatch.fundamentalHz,
            asianPercPatch.ombakBeatHz,
            asianPercPatch.decayMs.roundToInt()
        )
    } else {
        "%s | %.0fHZ | BRT %d%% | %dMS".format(
            Locale.ROOT,
            asianPercPatch.voiceType.shortLabel,
            asianPercPatch.fundamentalHz,
            (asianPercPatch.brightness * 100f).roundToInt(),
            asianPercPatch.decayMs.roundToInt()
        )
    }
    malletPatch != null -> {
        val artTag = malletPatch.articulation.shortLabel
        "%s/%s | %.0fHZ | STK %d%% | Q%.1f | %dMS".format(
            Locale.ROOT,
            malletPatch.instrument.shortLabel,
            artTag,
            malletPatch.fundamentalHz,
            (malletPatch.strikePosition * 100f).roundToInt(),
            malletPatch.resonatorQ,
            malletPatch.decayT60Ms.roundToInt()
        )
    }
    skankPatch != null -> {
        "%s/%s | %s%s | INV %d | %dMS".format(
            Locale.ROOT,
            skankPatch.style.shortLabel,
            skankPatch.articulation.shortLabel,
            Sub808Synth.noteName(skankPatch.rootMidi),
            ReggaeSkankSynth.VOICING_NAMES.getOrElse(skankPatch.voicing) { "MIN" },
            skankPatch.inversion,
            skankPatch.decayMs.roundToInt()
        )
    }
    sfxPatch != null -> {
        "%s | %d->%dHZ | LFO %.1fHZ | %dMS".format(
            Locale.ROOT,
            sfxPatch.style.shortLabel,
            sfxPatch.freqHz.roundToInt(),
            sfxPatch.endFreqHz.roundToInt(),
            sfxPatch.lfoRateHz,
            sfxPatch.decayMs.roundToInt()
        )
    }
    arcadePatch != null -> {
        "%s | %dHZ | %dBIT | ARP %.0fHZ | %dMS".format(
            Locale.ROOT,
            arcadePatch.style.shortLabel,
            arcadePatch.freqHz.roundToInt(),
            arcadePatch.bits,
            arcadePatch.arpRateHz,
            arcadePatch.decayMs.roundToInt()
        )
    }
    glitchPatch != null -> {
        "%s | %dHZ | %dBIT | CRSH %d%% | %dMS".format(
            Locale.ROOT,
            glitchPatch.style.shortLabel,
            glitchPatch.freqHz.roundToInt(),
            glitchPatch.bits,
            (glitchPatch.crush * 100f).roundToInt(),
            glitchPatch.decayMs.roundToInt()
        )
    }
    vintageDrumPatch?.isMachineVoice == true -> {
        val info = VintageDrumSynth.presetInfo(vintageDrumPatch.presetId)
        "${info.machineTag} · 8 CTRL"
    }
    else -> if (pcm.isEmpty()) "EMPTY SLOT" else "%dMS | PCM".format(Locale.ROOT, (pcm.size * 1000L) / DrumSynth.SAMPLE_RATE)
    }
}

data class TweakDisplayValues(
    val pit: String,
    val dec: String,
    val ton: String,
    val drv: String,
    val pnc: String,
    val res: String
)

private fun formatCompactHz(hz: Float, fine: Boolean = false): String = when {
    fine && hz in 1000f..<10_000f -> "%.2fk".format(Locale.ROOT, hz / 1000f)
    hz >= 1000f -> "%.1fk".format(Locale.ROOT, hz / 1000f)
    else -> "%d".format(Locale.ROOT, hz.roundToInt())
}

private fun formatCompactMs(ms: Float): String =
    if (ms >= 1000f) "%.1fs".format(Locale.ROOT, ms / 1000f) else "%d".format(Locale.ROOT, ms.roundToInt())

fun KitPad.tweakDisplayValues(): TweakDisplayValues {
    val drumPatch = drumPatch
    val sub808Patch = sub808Patch
    val fmPatch = fmPatch
    val modalPatch = modalPatch
    val hybridPatch = hybridPatch
    val chipPatch = chipPatch
    val additivePatch = additivePatch
    val percPatch = percPatch
    val membranePatch = membranePatch
    val africanPercPatch = africanPercPatch
    val asianPercPatch = asianPercPatch
    val malletPatch = malletPatch
    val skankPatch = skankPatch
    val sfxPatch = sfxPatch
    val arcadePatch = arcadePatch
    val glitchPatch = glitchPatch
    val vintageDrumPatch = vintageDrumPatch
    return when {
    drumPatch != null -> TweakDisplayValues(
        pit = formatCompactHz(drumPatch.pitchHz),
        dec = formatCompactMs(drumPatch.decayMs),
        ton = formatCompactHz(drumPatch.toneHz),
        drv = "%d%%".format(Locale.ROOT, (drumPatch.drive * 100f).roundToInt()),
        pnc = "%d%%".format(Locale.ROOT, (drumPatch.transientPunch * 100f).roundToInt()),
        res = "%.1f".format(Locale.ROOT, drumPatch.resonance)
    )
    sub808Patch != null -> TweakDisplayValues(
        pit = Sub808Synth.noteName(sub808Patch.rootNote),
        dec = formatCompactMs(sub808Patch.decayMs),
        ton = formatCompactHz(sub808Patch.toneHz),
        drv = "%d%%".format(Locale.ROOT, (sub808Patch.drive * 100f).roundToInt()),
        pnc = "%d%%".format(Locale.ROOT, (sub808Patch.transientPunch * 100f).roundToInt()),
        res = "%.1f".format(Locale.ROOT, sub808Patch.resonance)
    )
    fmPatch != null -> TweakDisplayValues(
        pit = formatCompactHz(fmPatch.carrierHz),
        dec = formatCompactMs(fmPatch.decayMs),
        ton = formatCompactHz(fmPatch.toneHz),
        drv = "%d%%".format(Locale.ROOT, (fmPatch.drive * 100f).roundToInt()),
        pnc = "%d%%".format(Locale.ROOT, (fmPatch.transientPunch * 100f).roundToInt()),
        res = "%.1f".format(Locale.ROOT, fmPatch.resonance)
    )
    modalPatch != null -> TweakDisplayValues(
        pit = formatCompactHz(modalPatch.fundamentalHz),
        dec = formatCompactMs(modalPatch.decayMs),
        ton = formatCompactHz(modalPatch.toneHz),
        drv = "%d%%".format(Locale.ROOT, (modalPatch.drive * 100f).roundToInt()),
        pnc = "%d%%".format(Locale.ROOT, (modalPatch.transientPunch * 100f).roundToInt()),
        res = "Q%d".format(Locale.ROOT, modalPatch.resonanceQ.roundToInt())
    )
    hybridPatch != null -> TweakDisplayValues(
        pit = formatCompactHz(hybridPatch.baseHz),
        dec = formatCompactMs(hybridPatch.decayMs),
        ton = formatCompactHz(hybridPatch.toneHz),
        drv = "%d%%".format(Locale.ROOT, (hybridPatch.grit * 100f).roundToInt()),
        pnc = "%d%%".format(Locale.ROOT, (hybridPatch.attackMix * 100f).roundToInt()),
        res = "%.1f".format(Locale.ROOT, hybridPatch.filterQ)
    )
    chipPatch != null -> TweakDisplayValues(
        pit = formatCompactHz(chipPitchControlHz(chipPatch),
            fine = (chipPatch.megaDrivePsg || chipPatch.pokeyProgramVersion != 0) && chipPatch.waveform.isNoiseOnly),
        dec = formatCompactMs(chipPatch.decayMs),
        ton = formatCompactHz(
            if (chipPatch.usesRegisterChip && !chipPatch.sid6581 && !chipPatch.sid8580 &&
                !chipPatch.saa1099 && !chipPatch.amigaPaula &&
                chipPatch.waveform == ChipWaveform.HYBRID_TRI_LFSR
            ) chipNoiseClockHz(chipPatch) else chipPatch.toneHz,
            fine = chipPatch.hasRegisterNoiseBlend
        ),
        drv = "%d%%".format(Locale.ROOT, ((if (chipPatch.hasRegisterNoiseBlend) chipPatch.noiseMix else chipPatch.drive) * 100f).roundToInt()),
        pnc = "%d%%".format(Locale.ROOT, (chipPatch.transientPunch * 100f).roundToInt()),
        res = "%.1f".format(Locale.ROOT, chipPatch.resonance)
    )
    additivePatch != null -> TweakDisplayValues(
        pit = formatCompactHz(additivePatch.fundamentalHz),
        dec = formatCompactMs(additivePatch.decayMs),
        ton = formatCompactHz(additivePatch.toneHz),
        drv = "%d%%".format(Locale.ROOT, (additivePatch.drive * 100f).roundToInt()),
        pnc = "%d%%".format(Locale.ROOT, (additivePatch.transientPunch * 100f).roundToInt()),
        res = "%.1f".format(Locale.ROOT, additivePatch.resonance)
    )
    percPatch != null -> TweakDisplayValues(
        pit = formatCompactHz(percPatch.carrierHz),
        dec = formatCompactMs(percPatch.decayMs),
        ton = formatCompactHz(percPatch.toneHz),
        drv = "%d%%".format(Locale.ROOT, (percPatch.drive * 100f).roundToInt()),
        pnc = "%d%%".format(Locale.ROOT, (percPatch.slapSnap * 100f).roundToInt()),
        res = "%.1f".format(Locale.ROOT, percPatch.resonanceQ)
    )
    membranePatch != null -> TweakDisplayValues(
        pit = formatCompactHz(membranePatch.fundamentalHz),
        dec = formatCompactMs(membranePatch.decayMs),
        ton = formatCompactHz(membranePatch.cutoffHz),
        drv = "%d%%".format(Locale.ROOT, (membranePatch.drive * 100f).roundToInt()),
        pnc = "%d%%".format(Locale.ROOT, (membranePatch.malletHardness * 100f).roundToInt()),
        res = "%.1f".format(Locale.ROOT, membranePatch.resonanceQ)
    )
    africanPercPatch != null -> TweakDisplayValues(
        pit = "%.0fHz".format(Locale.ROOT, africanPercPatch.fundamentalHz),
        dec = formatCompactMs(africanPercPatch.decayMs),
        ton = formatCompactHz(africanPercPatch.cutoffHz),
        drv = "%d%%".format(Locale.ROOT, (africanPercPatch.drive * 100f).roundToInt()),
        pnc = "%d%%".format(Locale.ROOT, (africanPercPatch.buzzAmount * 100f).roundToInt()),
        res = "%.1f".format(Locale.ROOT, africanPercPatch.resonanceQ)
    )
    asianPercPatch != null -> TweakDisplayValues(
        pit = "%.0fHz".format(Locale.ROOT, asianPercPatch.fundamentalHz),
        dec = formatCompactMs(asianPercPatch.decayMs),
        ton = formatCompactHz(asianPercPatch.cutoffHz),
        drv = "%d%%".format(Locale.ROOT, (asianPercPatch.drive * 100f).roundToInt()),
        pnc = if (asianPercPatch.supportsOmbak) "%.1fHz".format(Locale.ROOT, asianPercPatch.ombakBeatHz)
            else "%d%%".format(Locale.ROOT, (asianPercPatch.brightness * 100f).roundToInt()),
        res = "%.1f".format(Locale.ROOT, asianPercPatch.resonanceQ)
    )
    malletPatch != null -> TweakDisplayValues(
        pit = formatCompactHz(malletPatch.fundamentalHz),
        dec = formatCompactMs(malletPatch.decayT60Ms),
        ton = formatCompactHz(malletPatch.toneHz),
        drv = "%d%%".format(Locale.ROOT, (malletPatch.drive * 100f).roundToInt()),
        pnc = "%d%%".format(Locale.ROOT, (malletPatch.malletHardness * 100f).roundToInt()),
        res = "%d%%".format(Locale.ROOT, (malletPatch.resonatorMix * 100f).roundToInt())
    )
    skankPatch != null -> TweakDisplayValues(
        pit = Sub808Synth.noteName(skankPatch.rootMidi),
        dec = formatCompactMs(skankPatch.decayMs),
        ton = formatCompactHz(skankPatch.toneHz),
        drv = "%d%%".format(Locale.ROOT, (skankPatch.drive * 100f).roundToInt()),
        pnc = "%.1fms".format(Locale.ROOT, skankPatch.strumMs),
        res = "%dct".format(Locale.ROOT, skankPatch.detuneCents.roundToInt())
    )
    sfxPatch != null -> TweakDisplayValues(
        pit = formatCompactHz(sfxPatch.freqHz),
        dec = formatCompactMs(sfxPatch.decayMs),
        ton = formatCompactHz(sfxPatch.toneHz),
        drv = "%d%%".format(Locale.ROOT, (sfxPatch.drive * 100f).roundToInt()),
        pnc = "%.1fHz".format(Locale.ROOT, sfxPatch.lfoRateHz),
        res = "%d%%".format(Locale.ROOT, (sfxPatch.resonance * 100f).roundToInt())
    )
    arcadePatch != null -> TweakDisplayValues(
        pit = formatCompactHz(arcadePatch.freqHz),
        dec = formatCompactMs(arcadePatch.decayMs),
        ton = formatCompactHz(arcadePatch.toneHz),
        drv = "%d%%".format(Locale.ROOT, (arcadePatch.drive * 100f).roundToInt()),
        pnc = "%db".format(Locale.ROOT, arcadePatch.bits),
        res = "%d%%".format(Locale.ROOT, (arcadePatch.noiseMix * 100f).roundToInt())
    )
    glitchPatch != null -> TweakDisplayValues(
        pit = formatCompactHz(glitchPatch.freqHz),
        dec = formatCompactMs(glitchPatch.decayMs),
        ton = formatCompactHz(glitchPatch.toneHz),
        drv = "%d%%".format(Locale.ROOT, (glitchPatch.drive * 100f).roundToInt()),
        pnc = "%d%%".format(Locale.ROOT, (glitchPatch.crush * 100f).roundToInt()),
        res = "%d%%".format(Locale.ROOT, (glitchPatch.noiseMix * 100f).roundToInt())
    )
    vintageDrumPatch != null -> {
        TweakDisplayValues(
            pit = "%+.0fst".format(Locale.ROOT, vintageDrumPatch.pitchSemitones),
            dec = "%d%%".format(Locale.ROOT, (vintageDrumPatch.decayScale * 100f).roundToInt()),
            ton = "%d%%".format(Locale.ROOT, (vintageDrumPatch.toneScale * 100f).roundToInt()),
            drv = "%d%%".format(Locale.ROOT, (vintageDrumPatch.drive * 100f).roundToInt()),
            pnc = "%+d%%".format(Locale.ROOT, (vintageDrumPatch.transientPunch * 100f).roundToInt()),
            res = "%+.1f".format(Locale.ROOT, vintageDrumPatch.resonance)
        )
    }
    else -> TweakDisplayValues(
        pit = if (pcm.isEmpty()) "EMPTY" else "PCM",
        dec = if (pcm.isEmpty()) "---" else "%d".format(Locale.ROOT, (pcm.size * 1000L) / DrumSynth.SAMPLE_RATE),
        ton = "---",
        drv = "---",
        pnc = "---",
        res = "---"
    )
    }
}

private fun chipNoiseClockHz(patch: ChipDrumPatch): Float = when {
    patch.dmgApu -> DmgChipKit.noiseClockHz(patch.lfsrRateHz)
    patch.megaDrivePsg -> MegaDrivePsgKit.noiseClockHz(patch.lfsrRateHz)
    patch.pokeyProgramVersion != 0 -> AtariPokeyKit.noiseClockHz(patch)
    patch.nesProgramVersion != 0 -> NesChipKit.noiseClockHz(patch.lfsrRateHz)
    else -> patch.lfsrRateHz
}

private fun chipPitchControlHz(patch: ChipDrumPatch): Float = when {
    patch.waveform.isNoiseOnly -> chipNoiseClockHz(patch)
    patch.megaDrivePsg -> MegaDrivePsgKit.toneClockHz(patch.baseHz)
    patch.pokeyProgramVersion != 0 -> AtariPokeyKit.toneHz(patch)
    patch.sid6581 || patch.sid8580 -> Sid6581.frequencyHz(Sid6581.frequencyWord(patch.baseHz.toDouble())).toFloat()
    else -> patch.baseHz
}

fun chipWaveformTag(patch: ChipDrumPatch): String = when {
    patch.pokeyProgramVersion != 0 -> AtariPokeyKit.waveformTag(patch)
    patch.dmgApu && patch.waveform == ChipWaveform.TRIANGLE_4BIT -> "WAV"
    patch.dmgApu && patch.waveform == ChipWaveform.HYBRID_TRI_LFSR -> "W+N"
    patch.megaDrivePsg && patch.waveform == ChipWaveform.HYBRID_TRI_LFSR -> "SQ+N"
    patch.megaDrivePsg && patch.waveform == ChipWaveform.LFSR_7BIT -> "PER"
    patch.megaDrivePsg && patch.waveform == ChipWaveform.LFSR_15BIT -> "WHT"
    patch.megaDrivePsg && patch.waveform == ChipWaveform.PULSE_50 -> "SQ"
    (patch.sid6581 || patch.sid8580) && patch.waveform == ChipWaveform.TRIANGLE_4BIT -> "TRI12"
    (patch.sid6581 || patch.sid8580) && patch.waveform == ChipWaveform.LFSR_15BIT -> "N23"
    (patch.sid6581 || patch.sid8580) && patch.waveform == ChipWaveform.HYBRID_TRI_LFSR -> "TRI+N"
    else -> chipWaveformTag(patch.waveform)
}

fun chipWaveformTag(waveform: ChipWaveform): String = when (waveform) {
    ChipWaveform.PULSE_12_5 -> "P12"
    ChipWaveform.PULSE_25 -> "P25"
    ChipWaveform.PULSE_50 -> "P50"
    ChipWaveform.PULSE_75 -> "P75"
    ChipWaveform.TRIANGLE_4BIT -> "TRI"
    ChipWaveform.LFSR_15BIT -> "L15"
    ChipWaveform.LFSR_7BIT -> "L07"
    ChipWaveform.HYBRID_TRI_LFSR -> "HYB"
    ChipWaveform.SID_RING_MOD -> "SID"
    ChipWaveform.DPCM_1BIT -> "DMC"
}

fun chipClockModeTag(patch: ChipDrumPatch): String = when {
    patch.sidNonlinearFilter -> "6581"
    patch.tickRateHz <= 0.5f -> "CONT"
    patch.tickRateHz >= 100f -> "120HZ"
    else -> "60HZ"
}

