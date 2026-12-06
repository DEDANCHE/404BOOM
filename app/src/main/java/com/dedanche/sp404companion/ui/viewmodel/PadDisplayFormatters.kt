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

fun KitPad.telemetrySummary(): String = when {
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
        }
        val wfTag = when (if (fmPatch.refined) fmPatch.operatorShape(1).waveform else fmPatch.operatorWaveform) {
            FmOperatorWaveform.SINE -> "SIN"
            FmOperatorWaveform.HALF_SINE -> "HLF"
            FmOperatorWaveform.ABS_SINE -> "ABS"
            FmOperatorWaveform.FEEDBACK_SAW -> "SAW"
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
    chipPatch != null -> {
        val wfTag = chipWaveformTag(chipPatch)
        if (chipPatch.usesRegisterChip) {
            val chip = when {
                chipPatch.dmgApu -> "DMG"
                chipPatch.megaDrivePsg -> "MD PSG"
                chipPatch.sid6581 -> "SID PAL"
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
    sfx2Patch != null -> "%s | %dHZ | %.1fHZ | FMT %.2f".format(
        Locale.ROOT,
        sfx2Patch.voice.defaultLabel.take(9),
        sfx2Patch.baseHz.roundToInt(),
        sfx2Patch.modRateHz,
        sfx2Patch.formantShift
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
        val artTag = when (malletPatch.articulation) {
            MalletArticulation.SINGLE -> "1H"
            MalletArticulation.DEAD_STROKE -> "DD"
            MalletArticulation.ROLL -> "RL"
        }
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
    vintageDrumPatch?.isRx5Voice == true ->
        "RX5 ${com.dedanche.sp404companion.core.audio.Rx5SampleBank.bitDepth(vintageDrumPatch.presetId) ?: 12}B 25kHz${if (vintageDrumPatch.reverse) " · REV" else ""}"
    vintageDrumPatch?.usesSampleBank == true -> {
        val info = VintageDrumSynth.presetInfo(vintageDrumPatch.presetId)
        when (info.machineId) {
            1 -> "LM2 8B${when {
                vintageDrumPatch.hasSampleTuning -> " · TUNE ±12ST"
                vintageDrumPatch.hasSampleHatDecay -> " · HH DEC"
                else -> " · FIXED"
            }}"
            0, 5 -> "${info.machineTag} 8B · CARD ${info.muteGroup} · ±6ST"
            3 -> {
                val bd = com.dedanche.sp404companion.core.audio.Tr707SampleBank.bitDepth(vintageDrumPatch.presetId) ?: 8
                val hz = com.dedanche.sp404companion.core.audio.Tr707SampleBank.clockHz(vintageDrumPatch.presetId) ?: 25_000
                val clk = if (hz == 12_500) "12.5kHz" else "25kHz"
                "TR-707 ${bd}B · $clk · FIXED"
            }
            4 -> "TR-727 · 44.1kHz · FIXED"
            6 -> "DRUMULATOR 8B µ-LAW · 26kHz"
            8 -> "TR-505 8B · 25kHz · FIXED"
            9 -> "RZ-1 8B · 20kHz · FIXED"
            10 -> "DRUMTRAKS 8B µ-LAW · TUNE 00-15"
            11 -> "SP-12 12B · 26kHz · TUNE ±12ST · DEC"
            else -> info.machineTag
        }
    }
    vintageDrumPatch != null -> {
        val patch = vintageDrumPatch
        val info = VintageDrumSynth.presetInfo(patch.presetId)
        val edit = patch.takeIf { it.modernMode }
        val modeTag = when {
            edit == null -> "ORIG"
            edit.modernStyle == 0 -> "MOD"
            else -> VintageDrumSynth.STYLE_LABELS.getOrElse(edit.modernStyle) { "MOD" }
        }
        val revTag = if (edit?.reverse == true) " REV" else ""
        "%s | %s%s | %+.0fST | %d%%".format(
            Locale.ROOT,
            info.machineTag,
            modeTag,
            revTag,
            edit?.pitchSemitones ?: 0f,
            ((edit?.decayScale ?: 1f) * 100f).roundToInt()
        )
    }
    else -> if (pcm.isEmpty()) "EMPTY SLOT" else "%dMS | PCM".format(Locale.ROOT, (pcm.size * 1000L) / DrumSynth.SAMPLE_RATE)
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

fun KitPad.tweakDisplayValues(): TweakDisplayValues = when {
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
    chipPatch != null -> TweakDisplayValues(
        pit = formatCompactHz(chipPitchControlHz(chipPatch),
            fine = (chipPatch.megaDrivePsg || chipPatch.pokeyProgramVersion != 0) && chipPatch.waveform.isNoiseOnly),
        dec = formatCompactMs(chipPatch.decayMs),
        ton = formatCompactHz(
            if (chipPatch.usesRegisterChip && !chipPatch.sid6581 && chipPatch.waveform == ChipWaveform.HYBRID_TRI_LFSR)
                chipNoiseClockHz(chipPatch) else chipPatch.toneHz,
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
    sfx2Patch != null -> TweakDisplayValues(
        pit = formatCompactHz(sfx2Patch.baseHz),
        dec = formatCompactMs(sfx2Patch.durationMs),
        ton = "%d%%".format(Locale.ROOT, (sfx2Patch.brightness * 100f).roundToInt()),
        drv = "%.1fH".format(Locale.ROOT, sfx2Patch.modRateHz),
        pnc = "%d%%".format(Locale.ROOT, (sfx2Patch.modDepth * 100f).roundToInt()),
        res = "%.1f".format(Locale.ROOT, sfx2Patch.resonanceQ)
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
    vintageDrumPatch != null -> {
        val info = VintageDrumSynth.presetInfo(vintageDrumPatch.presetId)
        val edit = vintageDrumPatch.takeIf { it.modernMode }
        TweakDisplayValues(
            pit = "%+.0fst".format(Locale.ROOT, edit?.pitchSemitones ?: 0f),
            dec = formatCompactMs(info.nominalDecayMs * (edit?.decayScale ?: 1f)),
            ton = "%d%%".format(Locale.ROOT, ((1f - (edit?.damping ?: 0f)) * 100f).roundToInt()),
            drv = "%d%%".format(Locale.ROOT, ((edit?.saturation ?: 0f) * 100f).roundToInt()),
            pnc = "%+d%%".format(Locale.ROOT, ((edit?.transientShaper ?: 0f) * 100f).roundToInt()),
            res = "%d%%".format(Locale.ROOT, ((edit?.resonance ?: 0f) * 100f).roundToInt())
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
    patch.sid6581 -> Sid6581.frequencyHz(Sid6581.frequencyWord(patch.baseHz.toDouble())).toFloat()
    else -> patch.baseHz
}

internal fun chipWaveformTag(patch: ChipDrumPatch): String = when {
    patch.pokeyProgramVersion != 0 -> AtariPokeyKit.waveformTag(patch)
    patch.dmgApu && patch.waveform == ChipWaveform.TRIANGLE_4BIT -> "WAV"
    patch.dmgApu && patch.waveform == ChipWaveform.HYBRID_TRI_LFSR -> "W+N"
    patch.megaDrivePsg && patch.waveform == ChipWaveform.HYBRID_TRI_LFSR -> "SQ+N"
    patch.megaDrivePsg && patch.waveform == ChipWaveform.LFSR_7BIT -> "PER"
    patch.megaDrivePsg && patch.waveform == ChipWaveform.LFSR_15BIT -> "WHT"
    patch.megaDrivePsg && patch.waveform == ChipWaveform.PULSE_50 -> "SQ"
    patch.sid6581 && patch.waveform == ChipWaveform.TRIANGLE_4BIT -> "TRI12"
    patch.sid6581 && patch.waveform == ChipWaveform.LFSR_15BIT -> "N23"
    patch.sid6581 && patch.waveform == ChipWaveform.HYBRID_TRI_LFSR -> "TRI+N"
    else -> chipWaveformTag(patch.waveform)
}

internal fun chipWaveformTag(waveform: ChipWaveform): String = when (waveform) {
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

internal fun chipClockModeTag(patch: ChipDrumPatch): String = when {
    patch.sidNonlinearFilter -> "6581"
    patch.tickRateHz <= 0.5f -> "CONT"
    patch.tickRateHz >= 100f -> "120HZ"
    else -> "60HZ"
}

