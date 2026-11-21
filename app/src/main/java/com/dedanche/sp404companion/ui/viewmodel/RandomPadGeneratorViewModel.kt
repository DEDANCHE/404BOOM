package com.dedanche.sp404companion.ui.viewmodel

import android.app.Application
import android.content.pm.ActivityInfo
import android.hardware.usb.UsbDevice
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.dedanche.sp404companion.core.audio.*
import com.dedanche.sp404companion.core.audio.AdditiveDrumGenre
import com.dedanche.sp404companion.core.audio.AdditiveDrumSynth
import com.dedanche.sp404companion.core.audio.AdditiveSpectralMode
import com.dedanche.sp404companion.core.audio.AsciiGrooveSequencer
import com.dedanche.sp404companion.core.audio.VoiceArticulation
import com.dedanche.sp404companion.core.audio.articulation
import com.dedanche.sp404companion.core.audio.articulations
import com.dedanche.sp404companion.core.audio.voice
import com.dedanche.sp404companion.core.audio.AudioDecoder
import com.dedanche.sp404companion.core.audio.ChopMode
import com.dedanche.sp404companion.core.audio.DecodedAudio
import com.dedanche.sp404companion.core.audio.LiveMacroFilterPreset
import com.dedanche.sp404companion.core.audio.PadBlendConfig
import com.dedanche.sp404companion.core.audio.PadBlender
import com.dedanche.sp404companion.core.audio.SampleSlicer
import com.dedanche.sp404companion.core.audio.BentCircuitMode
import com.dedanche.sp404companion.core.audio.BiquadFilter
import com.dedanche.sp404companion.core.audio.BrassHornGenre
import com.dedanche.sp404companion.core.audio.BrassHornPatch
import com.dedanche.sp404companion.core.audio.BrassHornSynth
import com.dedanche.sp404companion.core.audio.ChipDrumGenre
import com.dedanche.sp404companion.core.audio.ChipDrumSynth
import com.dedanche.sp404companion.core.audio.ChokeGroups
import com.dedanche.sp404companion.core.audio.ChordQuality
import com.dedanche.sp404companion.core.audio.ChordStabGenre
import com.dedanche.sp404companion.core.audio.ChordStabSynth
import com.dedanche.sp404companion.core.audio.CircuitBentGenre
import com.dedanche.sp404companion.core.audio.CircuitBentPatch
import com.dedanche.sp404companion.core.audio.CircuitBentSynth
import com.dedanche.sp404companion.core.audio.AfricanPercGenre
import com.dedanche.sp404companion.core.audio.AfricanPercPatch
import com.dedanche.sp404companion.core.audio.AfricanPercSynth
import com.dedanche.sp404companion.core.audio.AsianPercGenre
import com.dedanche.sp404companion.core.audio.AsianPercPatch
import com.dedanche.sp404companion.core.audio.AsianPercSynth
import com.dedanche.sp404companion.core.audio.AsianPercVoice
import com.dedanche.sp404companion.core.audio.ClubStabGenre
import com.dedanche.sp404companion.core.audio.ClubStabPatch
import com.dedanche.sp404companion.core.audio.ClubStabSynth
import com.dedanche.sp404companion.core.audio.DriveCharacter
import com.dedanche.sp404companion.core.audio.DrumSynth
import com.dedanche.sp404companion.core.audio.DubSirenGenre
import com.dedanche.sp404companion.core.audio.DubSirenPatch
import com.dedanche.sp404companion.core.audio.DubSirenSynth
import com.dedanche.sp404companion.core.audio.FmDrumGenre
import com.dedanche.sp404companion.core.audio.FmDrumSynth
import com.dedanche.sp404companion.core.audio.HandPercArticulation
import com.dedanche.sp404companion.core.audio.HandPercBody
import com.dedanche.sp404companion.core.audio.HandPercGenre
import com.dedanche.sp404companion.core.audio.HandPercPatch
import com.dedanche.sp404companion.core.audio.HandPercSynth
import com.dedanche.sp404companion.core.audio.HybridKitGenre
import com.dedanche.sp404companion.core.audio.HybridKitGenerator
import com.dedanche.sp404companion.core.audio.KitDynamicsMode
import com.dedanche.sp404companion.core.audio.KitFlavor
import com.dedanche.sp404companion.core.audio.KitGenerator
import com.dedanche.sp404companion.core.audio.KitPad
import com.dedanche.sp404companion.core.audio.KitShaper
import com.dedanche.sp404companion.core.audio.KitShapingConfig
import com.dedanche.sp404companion.core.audio.MasterColorMode
import com.dedanche.sp404companion.core.audio.MasterColorProcessor
import com.dedanche.sp404companion.core.audio.MembraneDrumGenre
import com.dedanche.sp404companion.core.audio.MembraneDrumPatch
import com.dedanche.sp404companion.core.audio.MembraneDrumSynth
import com.dedanche.sp404companion.core.audio.MembranePadRole
import com.dedanche.sp404companion.core.audio.ModalDrumGenre
import com.dedanche.sp404companion.core.audio.ModalDrumSynth
import com.dedanche.sp404companion.core.audio.MusicalScale
import com.dedanche.sp404companion.core.audio.GroovePattern
import com.dedanche.sp404companion.core.audio.GroovePreset
import com.dedanche.sp404companion.core.audio.PadPreviewPlayer
import com.dedanche.sp404companion.core.audio.PolyStackTimbre
import com.dedanche.sp404companion.core.audio.PreviewAudioRouting
import com.dedanche.sp404companion.core.audio.ResonantSvf
import com.dedanche.sp404companion.core.audio.SuperPluckGenre
import com.dedanche.sp404companion.core.audio.SuperPluckPatch
import com.dedanche.sp404companion.core.audio.SuperPluckSynth
import com.dedanche.sp404companion.core.audio.SirenWaveMode
import com.dedanche.sp404companion.core.audio.Sub808Genre
import com.dedanche.sp404companion.core.audio.Sub808KitGenerator
import com.dedanche.sp404companion.core.audio.Sub808Synth
import com.dedanche.sp404companion.core.audio.SynthAudioCommon
import com.dedanche.sp404companion.core.audio.TailLimitMode
import com.dedanche.sp404companion.core.audio.suggestedBpm
import com.dedanche.sp404companion.core.audio.validated
import com.dedanche.sp404companion.core.storage.BatchBankEntry
import com.dedanche.sp404companion.core.storage.KitShareCodec
import com.dedanche.sp404companion.core.storage.LocalKitStorage
import com.dedanche.sp404companion.core.storage.PresetVaultStorage
import com.dedanche.sp404companion.core.storage.SavedUserKit
import com.dedanche.sp404companion.core.usb.BusFxRoutingMode
import com.dedanche.sp404companion.core.usb.Sp404FxBus
import com.dedanche.sp404companion.core.usb.Sp404UsbBankExporter
import com.dedanche.sp404companion.core.usb.Sp404UsbMidiTrigger
import com.dedanche.sp404companion.core.usb.Sp404UsbProtocol
import com.dedanche.sp404companion.core.usb.UsbExportTarget
import com.dedanche.sp404companion.core.usb.WavBitFormat
import com.dedanche.sp404companion.core.usb.UsbMidiLiveTarget
import com.dedanche.sp404companion.core.usb.UsbPowerMonitor
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sqrt
import kotlin.random.Random

enum class AsciiTheme(
    val label: String,
    val fgHex: Long,
    val bgHex: Long,
    val dimHex: Long,
    val accentHex: Long = fgHex,
    val padPaletteHex: List<Long> = emptyList()
) {
    SP404_MKII(
        label = "SP-404 MKII",
        fgHex = 0xFFFF7A00,
        bgHex = 0xFF141619,
        dimHex = 0xFFB86B28,
        accentHex = 0xFF00E5FF
    ),
    BW(
        label = "B&W MONO",
        fgHex = 0xFFFFFFFF,
        bgHex = 0xFF000000,
        dimHex = 0xFF9E9E9E,
        accentHex = 0xFFFFFFFF
    ),
    PRISM(
        label = "PRISM",
        fgHex = 0xFFF5F5FA,
        bgHex = 0xFF09090E,
        dimHex = 0xFF9A9AB8,
        accentHex = 0xFFFF4081,
        padPaletteHex = listOf(
            0xFFFF4560,
            0xFFFF9100,
            0xFFFFD600,
            0xFF00E676,
            0xFF4D94FF,
            0xFFE040FB
        )
    ),
    BLUE(
        label = "CYBER BLUE",
        fgHex = 0xFF38C6FF,
        bgHex = 0xFF030A14,
        dimHex = 0xFF4F93C2,
        accentHex = 0xFF80D8FF
    ),
    GREEN(
        label = "PHOSPHOR GREEN",
        fgHex = 0xFF33FF66,
        bgHex = 0xFF040A06,
        dimHex = 0xFF3BB35C,
        accentHex = 0xFF69F0AE
    ),
    AMBER(
        label = "AMBER CRT",
        fgHex = 0xFFFFB000,
        bgHex = 0xFF0A0804,
        dimHex = 0xFFB88628,
        accentHex = 0xFFFFCA28
    ),
    PINK(
        label = "NEON PINK",
        fgHex = 0xFFFF66B2,
        bgHex = 0xFF10040B,
        dimHex = 0xFFC05C8E,
        accentHex = 0xFFFF9CE3
    ),
    PURPLE(
        label = "ULTRAVIOLET",
        fgHex = 0xFFB87CFF,
        bgHex = 0xFF090412,
        dimHex = 0xFF8C66C4,
        accentHex = 0xFFD9B8FF
    ),
    BROWN(
        label = "ESPRESSO",
        fgHex = 0xFFD99B66,
        bgHex = 0xFF120B07,
        dimHex = 0xFF9E6E47,
        accentHex = 0xFFFFC18A
    )
}

enum class ScreenOrientationMode(val label: String, val activityOrientation: Int) {
    AUTO("AUTO ROTATE", ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED),
    PORTRAIT("PORTRAIT", ActivityInfo.SCREEN_ORIENTATION_PORTRAIT),
    LANDSCAPE("LANDSCAPE", ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE)
}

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
        val wfTag = when (fmPatch.operatorWaveform) {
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
    chipPatch != null -> "%dHZ | %dMS | %.1fK | DRV %d%%".format(
        Locale.ROOT,
        (if (chipPatch.waveform.isNoiseOnly) chipPatch.lfsrRateHz else chipPatch.baseHz).roundToInt(),
        chipPatch.decayMs.roundToInt(),
        chipPatch.toneHz / 1000f,
        (chipPatch.drive * 100f).roundToInt()
    )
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
    chordPatch != null -> {
        val invTag = if (chordPatch.inversion >= 0) "+${chordPatch.inversion}" else "${chordPatch.inversion}"
        val sprTag = if (chordPatch.articulation == VoiceArticulation.BACKWARD) "REV" else if (chordPatch.spreadVoicing) "SPR" else "CLS"
        "%s%s %s %s | %s | %.1fK | E%d%%".format(
            Locale.ROOT,
            Sub808Synth.noteName(chordPatch.rootMidi),
            chordPatch.quality.shortLabel,
            invTag,
            sprTag,
            chordPatch.timbre.shortLabel.take(5).uppercase(),
            chordPatch.cutoffHz / 1000f,
            (chordPatch.tapeEchoMix * 100f).roundToInt()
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
    sfxPatch != null -> "%s | %dHZ | %s | SP %d%% | EC %d%%".format(
        Locale.ROOT,
        sfxPatch.mode.shortLabel.take(5),
        sfxPatch.carrierHz.roundToInt(),
        sfxPatch.echoMode.shortLabel,
        (sfxPatch.springMix * 100f).roundToInt(),
        (sfxPatch.tapeEchoMix * 100f).roundToInt()
    )
    bentPatch != null -> "%s | %dHZ | STV %d%% | BND %d%%".format(
        Locale.ROOT,
        bentPatch.mode.shortLabel.take(5),
        bentPatch.carrierHz.roundToInt(),
        (bentPatch.clockStarve * 100f).roundToInt(),
        (bentPatch.bendIntensity * 100f).roundToInt()
    )
    membranePatch != null -> "%s | %dHZ | BLM %d%% | SHL %d%%".format(
        Locale.ROOT,
        membranePatch.role.name.take(5),
        membranePatch.fundamentalHz.roundToInt(),
        (membranePatch.tensionBloom * 100f).roundToInt(),
        (membranePatch.shellResonance * 100f).roundToInt()
    )
    brassPatch != null -> {
        val mute = brassPatch.effectiveMute()
        val voiceTag = if (mute != com.dedanche.sp404companion.core.audio.BrassMuteType.OPEN) {
            mute.shortTag.uppercase(Locale.ROOT)
        } else {
            brassPatch.instrument.shortTag.uppercase(Locale.ROOT)
        }
        val artTag = brassPatch.articulation.shortTag.ifEmpty { "STAB" }.uppercase(Locale.ROOT)
        "%s %s | BRS %d%% | FLT %.1fK | %s".format(
            Locale.ROOT,
            voiceTag,
            Sub808Synth.noteName(brassPatch.rootMidi),
            (brassPatch.brassiness * 100f).roundToInt(),
            brassPatch.flareCutoffHz / 1000f,
            artTag
        )
    }
    pluckPatch != null -> "%s %s | FLT %.1fK | ECH %d%%".format(
        Locale.ROOT,
        pluckPatch.resolvedMode().shortTag.uppercase(Locale.ROOT),
        Sub808Synth.noteName(pluckPatch.rootMidi),
        pluckPatch.filterStartHz / 1000f,
        (pluckPatch.echoMix * 100f).roundToInt()
    )
    clubStabPatch != null -> "%s %s%s | %.1fK | SLP %d%%".format(
        Locale.ROOT,
        clubStabPatch.resolvedStyle().shortTag.uppercase(Locale.ROOT),
        Sub808Synth.noteName(clubStabPatch.rootMidi),
        clubStabPatch.quality.shortLabel,
        clubStabPatch.cutoffHz / 1000f,
        (clubStabPatch.slapEchoMix * 100f).roundToInt()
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
    else -> if (pcm.isEmpty()) "EMPTY SLOT" else "%dMS | PCM".format(Locale.ROOT, (pcm.size * 1000) / DrumSynth.SAMPLE_RATE)
}

data class TweakDisplayValues(
    val pit: String,
    val dec: String,
    val ton: String,
    val drv: String,
    val pnc: String,
    val res: String
)

private fun formatCompactHz(hz: Float): String =
    if (hz >= 1000f) "%.1fk".format(Locale.ROOT, hz / 1000f) else "%d".format(Locale.ROOT, hz.roundToInt())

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
        pit = formatCompactHz(if (chipPatch.waveform.isNoiseOnly) chipPatch.lfsrRateHz else chipPatch.baseHz),
        dec = formatCompactMs(chipPatch.decayMs),
        ton = formatCompactHz(chipPatch.toneHz),
        drv = "%d%%".format(Locale.ROOT, (chipPatch.drive * 100f).roundToInt()),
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
    chordPatch != null -> TweakDisplayValues(
        pit = Sub808Synth.noteName(chordPatch.rootMidi),
        dec = formatCompactMs(chordPatch.decayMs),
        ton = formatCompactHz(chordPatch.cutoffHz),
        drv = "%d%%".format(Locale.ROOT, (chordPatch.drive * 100f).roundToInt()),
        pnc = "%d%%".format(Locale.ROOT, (chordPatch.transientPunch * 100f).roundToInt()),
        res = "%.1f".format(Locale.ROOT, chordPatch.resonance)
    )
    percPatch != null -> TweakDisplayValues(
        pit = formatCompactHz(percPatch.carrierHz),
        dec = formatCompactMs(percPatch.decayMs),
        ton = formatCompactHz(percPatch.toneHz),
        drv = "%d%%".format(Locale.ROOT, (percPatch.drive * 100f).roundToInt()),
        pnc = "%d%%".format(Locale.ROOT, (percPatch.slapSnap * 100f).roundToInt()),
        res = "%.1f".format(Locale.ROOT, percPatch.resonanceQ)
    )
    sfxPatch != null -> TweakDisplayValues(
        pit = formatCompactHz(sfxPatch.carrierHz),
        dec = formatCompactMs(sfxPatch.durationMs),
        ton = formatCompactHz(sfxPatch.cutoffHz),
        drv = "%d%%".format(Locale.ROOT, (sfxPatch.drive * 100f).roundToInt()),
        pnc = "S%d%%".format(Locale.ROOT, (sfxPatch.springMix * 100f).roundToInt()),
        res = "%.1f".format(Locale.ROOT, sfxPatch.resonanceQ)
    )
    bentPatch != null -> TweakDisplayValues(
        pit = formatCompactHz(bentPatch.carrierHz),
        dec = formatCompactMs(bentPatch.decayMs),
        ton = formatCompactHz(bentPatch.cutoffHz),
        drv = "%d%%".format(Locale.ROOT, (bentPatch.drive * 100f).roundToInt()),
        pnc = "B%d%%".format(Locale.ROOT, (bentPatch.bendIntensity * 100f).roundToInt()),
        res = "%.1f".format(Locale.ROOT, bentPatch.resonanceQ)
    )
    membranePatch != null -> TweakDisplayValues(
        pit = formatCompactHz(membranePatch.fundamentalHz),
        dec = formatCompactMs(membranePatch.decayMs),
        ton = formatCompactHz(membranePatch.cutoffHz),
        drv = "%d%%".format(Locale.ROOT, (membranePatch.drive * 100f).roundToInt()),
        pnc = "%d%%".format(Locale.ROOT, (membranePatch.malletHardness * 100f).roundToInt()),
        res = "%.1f".format(Locale.ROOT, membranePatch.resonanceQ)
    )
    brassPatch != null -> TweakDisplayValues(
        pit = Sub808Synth.noteName(brassPatch.rootMidi),
        dec = formatCompactMs(brassPatch.decayMs),
        ton = formatCompactHz(brassPatch.flareCutoffHz),
        drv = "%d%%".format(Locale.ROOT, (brassPatch.drive * 100f).roundToInt()),
        pnc = "%d%%".format(Locale.ROOT, (brassPatch.lipBuzz * 100f).roundToInt()),
        res = "%.1f".format(Locale.ROOT, brassPatch.resonanceQ)
    )
    pluckPatch != null -> TweakDisplayValues(
        pit = Sub808Synth.noteName(pluckPatch.rootMidi),
        dec = formatCompactMs(pluckPatch.decayMs),
        ton = formatCompactHz(pluckPatch.filterStartHz),
        drv = "%d%%".format(Locale.ROOT, (pluckPatch.drive * 100f).roundToInt()),
        pnc = "%dms".format(Locale.ROOT, pluckPatch.filterDecayMs.roundToInt()),
        res = "%.1f".format(Locale.ROOT, pluckPatch.resonanceQ)
    )
    clubStabPatch != null -> TweakDisplayValues(
        pit = Sub808Synth.noteName(clubStabPatch.rootMidi),
        dec = formatCompactMs(clubStabPatch.decayMs),
        ton = formatCompactHz(clubStabPatch.cutoffHz),
        drv = "%d%%".format(Locale.ROOT, (clubStabPatch.drive * 100f).roundToInt()),
        pnc = "%d%%".format(Locale.ROOT, (clubStabPatch.pianoHammer * 100f).roundToInt()),
        res = "%.1f".format(Locale.ROOT, clubStabPatch.resonanceQ)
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
    else -> TweakDisplayValues(
        pit = if (pcm.isEmpty()) "EMPTY" else "PCM",
        dec = if (pcm.isEmpty()) "---" else "%d".format(Locale.ROOT, (pcm.size * 1000) / DrumSynth.SAMPLE_RATE),
        ton = "---",
        drv = "---",
        pnc = "---",
        res = "---"
    )
}

data class PadSlotUi(
    val index: Int,
    val kitPad: KitPad,
    val isLocked: Boolean = false
)

data class CollectorDropTarget(
    val bankIndex: Int,
    val slotIndex: Int,
    val filledInBank: Int,
    val bankCount: Int
)

fun emptyCollectorBank(): List<PadSlotUi> =
    (0 until 16).map { idx -> PadSlotUi(idx, KitPad(padIndex = idx, name = "---", pcm = ShortArray(0)), isLocked = false) }

fun PadSlotUi.isEmptyCollectorSlot(): Boolean = kitPad.pcm.isEmpty()

private data class KitHistoryEntry<G>(
    val seedHex: String,
    val genre: G,
    val pads: List<PadSlotUi>,
    val rootNote: Int,
    val scale: MusicalScale
)

enum class MixtapeTemplate(val label: String, val defaultBpm: Int) {
    TRAP_DRILL("TRAP / DRILL (VA+808+CRD+BRS)", 140),
    BOOMBAP_LOFI("BOOM BAP / LO-FI (VA+808+CRD+SFX)", 92),
    AFRO_AMAPIANO("AFRO / AMAPIANO (AFR+808+MDL+CRD)", 114),
    CLUB_RAVE("CLUB / RAVE (STB+VA+FM+PLK)", 128),
    DUB_SOUNDSYSTEM("DUB SOUND SYSTEM (VA+808+CRD+SFX)", 136),
    CINEMA_WORLD("WORLD / CINEMA (ASI+PRC+LAT+BRS)", 118)
}

data class GeneratorUiState(
    val activeTab: Int = 0, // 0=VA, 1=808, 2=FM, 3=MDL, 4=CHP, 5=ADD, 6=CRD, 7=LAT, 9=SFX, 10=BNT, 11=HYB, 12=PRC, 13=BRS, 15=PLK, 16=STB, 17=AFR, 18=ASI, 19=OPT, 20=PADS
    // Tab 0: Virtual Analog Drum Synth State
    val selectedDrumGenre: KitFlavor = KitFlavor.TRAP_DRILL,
    val resolvedDrumGenre: KitFlavor = KitFlavor.TRAP_DRILL,
    val drumSeedHex: String = "0404",
    val drumPads: List<PadSlotUi> = emptyList(),
    val canPrevDrumKit: Boolean = false,
    val canNextDrumKit: Boolean = false,
    // Tab 1: 808 Sub Bass State
    val selected808Genre: Sub808Genre = Sub808Genre.TRAP_DRILL,
    val resolved808Genre: Sub808Genre = Sub808Genre.TRAP_DRILL,
    val sub808SeedHex: String = "0808",
    val sub808Pads: List<PadSlotUi> = emptyList(),
    val canPrev808Kit: Boolean = false,
    val canNext808Kit: Boolean = false,
    // Tab 2: FM Drum Synth State
    val selectedFmGenre: FmDrumGenre = FmDrumGenre.DIGITONE_CLUB,
    val resolvedFmGenre: FmDrumGenre = FmDrumGenre.DIGITONE_CLUB,
    val fmSeedHex: String = "0F04",
    val fmPads: List<PadSlotUi> = emptyList(),
    val canPrevFmKit: Boolean = false,
    val canNextFmKit: Boolean = false,
    // Tab 3: Physical Modeling Modal Engine State
    val selectedModalGenre: ModalDrumGenre = ModalDrumGenre.AMAPIANO_LOG,
    val resolvedModalGenre: ModalDrumGenre = ModalDrumGenre.AMAPIANO_LOG,
    val modalSeedHex: String = "0D04",
    val modalPads: List<PadSlotUi> = emptyList(),
    val canPrevModalKit: Boolean = false,
    val canNextModalKit: Boolean = false,
    // Tab 4: 8-Bit Chiptune / PSG & LFSR Engine State
    val selectedChipGenre: ChipDrumGenre = ChipDrumGenre.GAMEBOY_DMG,
    val resolvedChipGenre: ChipDrumGenre = ChipDrumGenre.GAMEBOY_DMG,
    val chipSeedHex: String = "0C04",
    val chipPads: List<PadSlotUi> = emptyList(),
    val canPrevChipKit: Boolean = false,
    val canNextChipKit: Boolean = false,
    // Tab 5: Spectral Additive Engine State
    val selectedAdditiveGenre: AdditiveDrumGenre = AdditiveDrumGenre.CRYSTAL_GLASS,
    val resolvedAdditiveGenre: AdditiveDrumGenre = AdditiveDrumGenre.CRYSTAL_GLASS,
    val additiveSeedHex: String = "0A04",
    val additivePads: List<PadSlotUi> = emptyList(),
    val canPrevAdditiveKit: Boolean = false,
    val canNextAdditiveKit: Boolean = false,
    // Tab 6: Chord Stab & Tape/Rompler Poly-Stack Engine State
    val selectedChordGenre: ChordStabGenre = ChordStabGenre.DUB_TECHNO,
    val resolvedChordGenre: ChordStabGenre = ChordStabGenre.DUB_TECHNO,
    val chordSeedHex: String = "0C4D",
    val chordPads: List<PadSlotUi> = emptyList(),
    val canPrevChordKit: Boolean = false,
    val canNextChordKit: Boolean = false,
    // Tab 7: Afro-Latin & Hand-Percussion Specialist Engine State
    val selectedPercGenre: HandPercGenre = HandPercGenre.SALSA_CUBANA,
    val resolvedPercGenre: HandPercGenre = HandPercGenre.SALSA_CUBANA,
    val percSeedHex: String = "0B3C",
    val percPads: List<PadSlotUi> = emptyList(),
    val canPrevPercKit: Boolean = false,
    val canNextPercKit: Boolean = false,
    // Tab 9: Dub Siren, Spring-Reverb & Sound-System FX State
    val selectedSfxGenre: DubSirenGenre = DubSirenGenre.ROOTS_DUB_SIREN,
    val resolvedSfxGenre: DubSirenGenre = DubSirenGenre.ROOTS_DUB_SIREN,
    val sfxSeedHex: String = "1979",
    val sfxPads: List<PadSlotUi> = emptyList(),
    val canPrevSfxKit: Boolean = false,
    val canNextSfxKit: Boolean = false,
    // Tab 10: Circuit-Bent Toy & Clock-Starved Glitch State
    val selectedBentGenre: CircuitBentGenre = CircuitBentGenre.SPEAK_BENT,
    val resolvedBentGenre: CircuitBentGenre = CircuitBentGenre.SPEAK_BENT,
    val bentSeedHex: String = "8008",
    val bentPads: List<PadSlotUi> = emptyList(),
    val canPrevBentKit: Boolean = false,
    val canNextBentKit: Boolean = false,
    // Tab 11: Cross-Engine Hybrid Kit Mode State
    val selectedHybridGenre: HybridKitGenre = HybridKitGenre.TRAP_DRILL_HYBRID,
    val resolvedHybridGenre: HybridKitGenre = HybridKitGenre.TRAP_DRILL_HYBRID,
    val hybridSeedHex: String = "0704",
    val hybridPads: List<PadSlotUi> = emptyList(),
    val canPrevHybridKit: Boolean = false,
    val canNextHybridKit: Boolean = false,
    // Tab 12: 2D Bessel Membrane & Taiko/Frame-Drum Engine State
    val selectedMembraneGenre: MembraneDrumGenre = MembraneDrumGenre.TAIKO_CINEMA,
    val resolvedMembraneGenre: MembraneDrumGenre = MembraneDrumGenre.TAIKO_CINEMA,
    val membraneSeedHex: String = "0D12",
    val membranePads: List<PadSlotUi> = emptyList(),
    val canPrevMembraneKit: Boolean = false,
    val canNextMembraneKit: Boolean = false,
    // Tab 13: Brass / Lip-Reed & Horn Section Engine State
    val selectedBrassGenre: BrassHornGenre = BrassHornGenre.ORCH_STAB,
    val resolvedBrassGenre: BrassHornGenre = BrassHornGenre.ORCH_STAB,
    val brassSeedHex: String = "0B13",
    val brassPads: List<PadSlotUi> = emptyList(),
    val canPrevBrassKit: Boolean = false,
    val canNextBrassKit: Boolean = false,
    // Tab 15: Super-Pluck & Snappy Filter-Pluck Engine State
    val selectedPluckGenre: SuperPluckGenre = SuperPluckGenre.PROG_HOUSE_PLK,
    val resolvedPluckGenre: SuperPluckGenre = SuperPluckGenre.PROG_HOUSE_PLK,
    val pluckSeedHex: String = "0F15",
    val pluckPads: List<PadSlotUi> = emptyList(),
    val canPrevPluckKit: Boolean = false,
    val canNextPluckKit: Boolean = false,
    // Tab 16: 90s Club / UKG / House Stab Engine State
    val selectedClubStabGenre: ClubStabGenre = ClubStabGenre.HOUSE_90S_M1,
    val resolvedClubStabGenre: ClubStabGenre = ClubStabGenre.HOUSE_90S_M1,
    val clubStabSeedHex: String = "0C16",
    val clubStabPads: List<PadSlotUi> = emptyList(),
    val canPrevClubStabKit: Boolean = false,
    val canNextClubStabKit: Boolean = false,
    // Tab 17: African Percussion & Poly-Rhythmic Ensemble State
    val selectedAfricanPercGenre: AfricanPercGenre = AfricanPercGenre.WEST_AFRICAN_MANDE,
    val resolvedAfricanPercGenre: AfricanPercGenre = AfricanPercGenre.WEST_AFRICAN_MANDE,
    val africanPercSeedHex: String = "0A17",
    val africanPercPads: List<PadSlotUi> = emptyList(),
    val canPrevAfricanPercKit: Boolean = false,
    val canNextAfricanPercKit: Boolean = false,
    // Tab 18: Asian Percussion, Gamelan & Taiko Ensemble State
    val selectedAsianPercGenre: AsianPercGenre = AsianPercGenre.TAIKO_MATSURI,
    val resolvedAsianPercGenre: AsianPercGenre = AsianPercGenre.TAIKO_MATSURI,
    val asianPercSeedHex: String = "0A18",
    val asianPercPads: List<PadSlotUi> = emptyList(),
    val canPrevAsianPercKit: Boolean = false,
    val canNextAsianPercKit: Boolean = false,
    // 16-Step ASCII Groove Auditioner & Pattern Grid State
    val isGroovePlaying: Boolean = false,
    val currentGrooveStep: Int = -1,
    val grooveBpmOverride: Int? = null,
    val groovePreset: GroovePreset = GroovePreset.AUTO,
    val grooveSwingOverride: Int? = null,
    val customGrooveSteps: List<List<Int>>? = null,
    val showGrooveGrid: Boolean = false,
    val selectedPadIndex: Int = 0,
    val showPadTweak: Boolean = true,
    // Shared Runtime & Options
    val selectedScale: MusicalScale = MusicalScale.NATURAL_MINOR,
    val rootNote: Int = 36, // C2 (36..47)
    val activePadIndices: Set<Int> = emptySet(),
    val usbConnected: Boolean = false,
    val powerDrainWarning: Boolean = false,
    val isExporting: Boolean = false,
    val statusMessage: String = "READY",
    val exportTarget: UsbExportTarget = UsbExportTarget.DIRECT_BANK,
    val exportUsb404Banks: Boolean = true,
    val exportWavFormats: Set<WavBitFormat> = setOf(WavBitFormat.PCM_16BIT),
    val exportAsZip: Boolean = true,
    val exportStereo: Boolean = true,
    val busFxMode: BusFxRoutingMode = BusFxRoutingMode.AUTO_MIX,
    val midiLiveTarget: UsbMidiLiveTarget = UsbMidiLiveTarget.OFF,
    val tailLimitMode: TailLimitMode = TailLimitMode.FULL,
    val dynamicsMode: KitDynamicsMode = KitDynamicsMode.HARD_127,
    val masterColorMode: MasterColorMode = MasterColorMode.CLEAN,
    val orientationMode: ScreenOrientationMode = ScreenOrientationMode.AUTO,
    val targetProject: Int = 1, // 1..16
    val keepLocksOnGenreChange: Boolean = true,
    val autoRollOnGenreChange: Boolean = true,
    val asciiTheme: AsciiTheme = AsciiTheme.PRISM,
    val hapticsEnabled: Boolean = true,
    val previewAudioRouting: PreviewAudioRouting = PreviewAudioRouting.PHONE_LOCAL,
    val liveMacroFilter: LiveMacroFilterPreset = LiveMacroFilterPreset.OFF,
    // Custom User Kit Vault & Share Code State
    val savedKits: List<SavedUserKit> = emptyList(),
    val vaultSearchQuery: String = "",
    val vaultFavoritesOnly: Boolean = false,
    // Hardware SP-404MKII Companion Live MIDI & Inspector State
    val midiClockSyncEnabled: Boolean = false,
    val hardwareBus1FxOn: Boolean = true,
    val hardwareBus2FxOn: Boolean = true,
    val hardwareBankVolume: Int = 100,
    val hardwareInspectBank: Char = 'A',
    val hardwareInspectResults: List<Sp404UsbProtocol.ParsedPadBlockMetadata> = emptyList(),
    // Sample Import & Auto-Chop State
    val showSampleChopModal: Boolean = false,
    val importedSampleName: String = "",
    val importedSampleAudio: DecodedAudio? = null,
    val importedEstimatedBpm: Float? = null,
    // Multi-Bank Batch Queue State (Bank 'A'..'J' -> BatchBankEntry)
    val batchQueue: Map<Char, BatchBankEntry> = emptyMap(),
    // Tab 20: Custom [PADS] Collector Banks (multi-bank 16 empty pads)
    val collectorBanks: List<List<PadSlotUi>> = listOf(emptyCollectorBank()),
    val activeCollectorBankIndex: Int = 0
) {
    val isPadsTab: Boolean get() = activeTab == 20
    val currentCollectorBank: List<PadSlotUi>
        get() = collectorBanks.getOrElse(activeCollectorBankIndex) { collectorBanks.firstOrNull() ?: emptyCollectorBank() }

    /**
     * Resolves the exact [bankIndex], [slotIndex], filled count, and total bank count matching
     * [RandomPadGeneratorViewModel.dropPadToCollector]'s placement strategy.
     */
    fun nextCollectorTarget(): CollectorDropTarget {
        val banks = collectorBanks.ifEmpty { listOf(emptyCollectorBank()) }
        val curBankIdx = activeCollectorBankIndex.coerceIn(0, banks.lastIndex)
        val preferredIdx = if (banks[curBankIdx].any { it.isEmptyCollectorSlot() }) {
            curBankIdx
        } else {
            banks.indexOfFirst { bank -> bank.any { it.isEmptyCollectorSlot() } }
        }
        return if (preferredIdx >= 0) {
            val bank = banks[preferredIdx]
            val slotIdx = bank.indexOfFirst { it.isEmptyCollectorSlot() }.coerceAtLeast(0)
            CollectorDropTarget(
                bankIndex = preferredIdx,
                slotIndex = slotIdx,
                filledInBank = bank.count { !it.isEmptyCollectorSlot() },
                bankCount = banks.size
            )
        } else {
            CollectorDropTarget(
                bankIndex = banks.size,
                slotIndex = 0,
                filledInBank = 0,
                bankCount = banks.size
            )
        }
    }
    val is808Tab: Boolean get() = activeTab == 1
    val isFmTab: Boolean get() = activeTab == 2
    val isModalTab: Boolean get() = activeTab == 3
    val isChipTab: Boolean get() = activeTab == 4
    val isAdditiveTab: Boolean get() = activeTab == 5
    val isChordTab: Boolean get() = activeTab == 6
    val isPercTab: Boolean get() = activeTab == 7
    val isSfxTab: Boolean get() = activeTab == 9
    val isBentTab: Boolean get() = activeTab == 10
    val isHybridTab: Boolean get() = activeTab == 11
    val isMembraneTab: Boolean get() = activeTab == 12
    val isBrassTab: Boolean get() = activeTab == 13
    val isPluckTab: Boolean get() = activeTab == 15
    val isClubStabTab: Boolean get() = activeTab == 16
    val isAfricanPercTab: Boolean get() = activeTab == 17
    val isAsianPercTab: Boolean get() = activeTab == 18

    val activeBpm: Int
        get() = grooveBpmOverride ?: when (activeTab) {
            1 -> resolved808Genre.suggestedBpm()
            2 -> resolvedFmGenre.suggestedBpm()
            3 -> resolvedModalGenre.suggestedBpm()
            4 -> resolvedChipGenre.suggestedBpm()
            5 -> resolvedAdditiveGenre.suggestedBpm()
            6 -> resolvedChordGenre.suggestedBpm()
            7 -> resolvedPercGenre.suggestedBpm()
            9 -> resolvedSfxGenre.suggestedBpm()
            10 -> resolvedBentGenre.suggestedBpm()
            11 -> resolvedHybridGenre.suggestedBpm()
            12 -> resolvedMembraneGenre.suggestedBpm()
            13 -> resolvedBrassGenre.suggestedBpm()
            15 -> resolvedPluckGenre.suggestedBpm()
            16 -> resolvedClubStabGenre.suggestedBpm()
            17 -> resolvedAfricanPercGenre.suggestedBpm()
            18 -> resolvedAsianPercGenre.suggestedBpm()
            20 -> 120
            else -> resolvedDrumGenre.suggestedBpm()
        }

    val activePads: List<PadSlotUi>
        get() = when (activeTab) {
            1 -> sub808Pads
            2 -> fmPads
            3 -> modalPads
            4 -> chipPads
            5 -> additivePads
            6 -> chordPads
            7 -> percPads
            9 -> sfxPads
            10 -> bentPads
            11 -> hybridPads
            12 -> membranePads
            13 -> brassPads
            15 -> pluckPads
            16 -> clubStabPads
            17 -> africanPercPads
            18 -> asianPercPads
            20 -> currentCollectorBank
            else -> drumPads
        }
    val canPrevActive: Boolean
        get() = when (activeTab) {
            1 -> canPrev808Kit
            2 -> canPrevFmKit
            3 -> canPrevModalKit
            4 -> canPrevChipKit
            5 -> canPrevAdditiveKit
            6 -> canPrevChordKit
            7 -> canPrevPercKit
            9 -> canPrevSfxKit
            10 -> canPrevBentKit
            11 -> canPrevHybridKit
            12 -> canPrevMembraneKit
            13 -> canPrevBrassKit
            15 -> canPrevPluckKit
            16 -> canPrevClubStabKit
            17 -> canPrevAfricanPercKit
            18 -> canPrevAsianPercKit
            20 -> false
            else -> canPrevDrumKit
        }
    val canNextActive: Boolean
        get() = when (activeTab) {
            1 -> canNext808Kit
            2 -> canNextFmKit
            3 -> canNextModalKit
            4 -> canNextChipKit
            5 -> canNextAdditiveKit
            6 -> canNextChordKit
            7 -> canNextPercKit
            9 -> canNextSfxKit
            10 -> canNextBentKit
            11 -> canNextHybridKit
            12 -> canNextMembraneKit
            13 -> canNextBrassKit
            15 -> canNextPluckKit
            16 -> canNextClubStabKit
            17 -> canNextAfricanPercKit
            18 -> canNextAsianPercKit
            20 -> false
            else -> canNextDrumKit
        }
}

internal fun mergeRolledPads(
    livePads: List<PadSlotUi>, rendered: List<KitPad>, renderedIndices: Set<Int>, initial: Boolean
): List<PadSlotUi> {
    if (initial || livePads.isEmpty()) return rendered.mapIndexed { index, pad -> PadSlotUi(index, pad) }
    return livePads.mapIndexed { index, slot ->
        if (slot.isLocked || index !in renderedIndices) slot else slot.copy(kitPad = rendered[index])
    }
}

private class EngineHistory<G>(private val maxEntries: Int = 3) {
    private val entries = ArrayList<KitHistoryEntry<G>>(maxEntries)
    private var cursor = -1

    @Synchronized
    fun push(seedHex: String, genre: G, pads: List<PadSlotUi>, rootNote: Int, scale: MusicalScale): Pair<Boolean, Boolean> {
        while (entries.size > cursor + 1) entries.removeAt(entries.lastIndex)
        if (entries.size >= maxEntries) entries.removeAt(0)
        entries.add(KitHistoryEntry(seedHex, genre, pads, rootNote, scale))
        cursor = entries.lastIndex
        return (cursor > 0) to (cursor < entries.lastIndex)
    }

    @Synchronized
    fun updateCurrentPads(pads: List<PadSlotUi>) {
        if (cursor in entries.indices) {
            entries[cursor] = entries[cursor].copy(pads = pads)
        }
    }

    @Synchronized
    fun prevPads(): List<PadSlotUi>? = if (cursor > 0) entries[cursor - 1].pads else null

    @Synchronized
    fun stepPrev(): Triple<KitHistoryEntry<G>, Boolean, Boolean>? {
        if (cursor <= 0) return null
        cursor--
        return Triple(entries[cursor], cursor > 0, cursor < entries.lastIndex)
    }

    @Synchronized
    fun stepNext(): Triple<KitHistoryEntry<G>, Boolean, Boolean>? {
        if (cursor >= entries.lastIndex) return null
        cursor++
        return Triple(entries[cursor], cursor > 0, cursor < entries.lastIndex)
    }
}

class RandomPadGeneratorViewModel(app: Application) : AndroidViewModel(app) {
    companion object {
        private const val MAX_HISTORY = 5
    }

    private val exporter = Sp404UsbBankExporter(app)
    private val storage = LocalKitStorage(app)
    private val vaultStorage = PresetVaultStorage(app)
    private val previewPlayer = PadPreviewPlayer(viewModelScope, app)
    val previewPeakLevel: StateFlow<Float> = previewPlayer.peakLevel
    val previewPerformance = previewPlayer.settings

    fun setPreviewPerformance(live808: Boolean? = null, legato: Boolean? = null, hold: Boolean? = null) {
        previewPlayer.setPerformance(live808, legato, hold)
    }

    fun releasePreviewPad(padIndex: Int, tab: Int = _state.value.activeTab) {
        previewPlayer.noteOff(tab * 16 + padIndex)
    }
    private val midiTrigger = Sp404UsbMidiTrigger(app, viewModelScope)
    private val powerMonitor = UsbPowerMonitor(app)

    private var drumRollJob: Job? = null
    private var sub808RollJob: Job? = null
    private var fmRollJob: Job? = null
    private var modalRollJob: Job? = null
    private var chipRollJob: Job? = null
    private var additiveRollJob: Job? = null
    private var chordRollJob: Job? = null
    private var percRollJob: Job? = null
    private var sfxRollJob: Job? = null
    private var bentRollJob: Job? = null
    private var hybridRollJob: Job? = null
    private var membraneRollJob: Job? = null
    private var brassRollJob: Job? = null
    private var pluckRollJob: Job? = null
    private var clubStabRollJob: Job? = null
    private var africanPercRollJob: Job? = null
    private var asianPercRollJob: Job? = null
    private var grooveJob: Job? = null
    private var tweakJob: Job? = null
    private var vaultLoadJob: Job? = null
    private var shareImportJob: Job? = null
    private var smpPullJob: Job? = null
    private var mixtapeBuildJob: Job? = null
    private var deferredRestoreJob: Job? = null
    private var persistJob: Job? = null
    private var lastKitTab: Int = 0
    private val padFlashJobs = mutableMapOf<Int, Job>()

    private val drumHistory = EngineHistory<KitFlavor>(MAX_HISTORY)
    private val sub808History = EngineHistory<Sub808Genre>(MAX_HISTORY)
    private val fmHistory = EngineHistory<FmDrumGenre>(MAX_HISTORY)
    private val modalHistory = EngineHistory<ModalDrumGenre>(MAX_HISTORY)
    private val chipHistory = EngineHistory<ChipDrumGenre>(MAX_HISTORY)
    private val additiveHistory = EngineHistory<AdditiveDrumGenre>(MAX_HISTORY)
    private val chordHistory = EngineHistory<ChordStabGenre>(MAX_HISTORY)
    private val percHistory = EngineHistory<HandPercGenre>(MAX_HISTORY)
    private val sfxHistory = EngineHistory<DubSirenGenre>(MAX_HISTORY)
    private val bentHistory = EngineHistory<CircuitBentGenre>(MAX_HISTORY)
    private val hybridHistory = EngineHistory<HybridKitGenre>(MAX_HISTORY)
    private val membraneHistory = EngineHistory<MembraneDrumGenre>(MAX_HISTORY)
    private val brassHistory = EngineHistory<BrassHornGenre>(MAX_HISTORY)
    private val pluckHistory = EngineHistory<SuperPluckGenre>(MAX_HISTORY)
    private val clubStabHistory = EngineHistory<ClubStabGenre>(MAX_HISTORY)
    private val africanPercHistory = EngineHistory<AfricanPercGenre>(MAX_HISTORY)
    private val asianPercHistory = EngineHistory<AsianPercGenre>(MAX_HISTORY)

    private var pendingLocalZipBank: Char = 'A'
    private var pendingLocalZipTab: Int = 0
    private var pendingCollectorBankIdx: Int = 0
    private val pendingCollectorUsbBanks = java.util.concurrent.atomic.AtomicReference<List<Pair<Int, List<KitPad>>>>(emptyList())
    private val pendingCollectorUsbExported: Boolean get() = pendingCollectorUsbBanks.get().isNotEmpty()

    private fun takePendingCollectorUsbBanks(): List<Pair<Int, List<KitPad>>> =
        pendingCollectorUsbBanks.getAndSet(emptyList())

    private fun isPadGridTab(tab: Int): Boolean = tab in 0..18 || tab == 20

    private val _state = MutableStateFlow(GeneratorUiState())
    val state: StateFlow<GeneratorUiState> = _state.asStateFlow()

    val availableDrumGenres: List<KitFlavor> = KitFlavor.entries.toList()
    val available808Genres: List<Sub808Genre> = Sub808Genre.entries.toList()
    val availableFmGenres: List<FmDrumGenre> = FmDrumGenre.entries.toList()
    val availableModalGenres: List<ModalDrumGenre> = ModalDrumGenre.entries.toList()
    val availableChipGenres: List<ChipDrumGenre> = ChipDrumGenre.entries.toList()
    val availableAdditiveGenres: List<AdditiveDrumGenre> = AdditiveDrumGenre.entries.toList()
    val availableChordGenres: List<ChordStabGenre> = ChordStabGenre.entries.toList()
    val availablePercGenres: List<HandPercGenre> = HandPercGenre.entries.toList()
    val availableSfxGenres: List<DubSirenGenre> = DubSirenGenre.entries.toList()
    val availableBentGenres: List<CircuitBentGenre> = CircuitBentGenre.entries.toList()
    val availableHybridGenres: List<HybridKitGenre> = HybridKitGenre.entries.toList()
    val availableMembraneGenres: List<MembraneDrumGenre> = MembraneDrumGenre.entries.toList()
    val availableBrassGenres: List<BrassHornGenre> = BrassHornGenre.entries.toList()
    val availablePluckGenres: List<SuperPluckGenre> = SuperPluckGenre.entries.toList()
    val availableClubStabGenres: List<ClubStabGenre> = ClubStabGenre.entries.toList()
    val availableAfricanPercGenres: List<AfricanPercGenre> = AfricanPercGenre.entries.toList()
    val availableAsianPercGenres: List<AsianPercGenre> = AsianPercGenre.entries.toList()

    init {
        viewModelScope.launch {
            powerMonitor.isPowerDrainWarningActive.collect { warn ->
                _state.update { it.copy(powerDrainWarning = warn) }
            }
        }
        refreshUsbStatus()
        viewModelScope.launch(Dispatchers.IO) {
            val startupPair = storage.loadStartup()
            if (startupPair != null) {
                val (restored, stateJson) = startupPair
                val resDrum = restored.resolvedDrumGenre ?: (if (restored.selectedDrumGenre == KitFlavor.RANDOM) KitFlavor.TRAP_DRILL else restored.selectedDrumGenre)
                val res808 = restored.resolved808Genre ?: (if (restored.selected808Genre == Sub808Genre.ANY) Sub808Genre.TRAP_DRILL else restored.selected808Genre)
                val resFm = restored.resolvedFmGenre ?: (if (restored.selectedFmGenre == FmDrumGenre.ANY) FmDrumGenre.DIGITONE_CLUB else restored.selectedFmGenre)
                val resModal = restored.resolvedModalGenre ?: (if (restored.selectedModalGenre == ModalDrumGenre.ANY) ModalDrumGenre.AMAPIANO_LOG else restored.selectedModalGenre)
                val resChip = restored.resolvedChipGenre ?: (if (restored.selectedChipGenre == ChipDrumGenre.ANY) ChipDrumGenre.GAMEBOY_DMG else restored.selectedChipGenre)
                val resAdditive = restored.resolvedAdditiveGenre ?: (if (restored.selectedAdditiveGenre == AdditiveDrumGenre.ANY) AdditiveDrumGenre.CRYSTAL_GLASS else restored.selectedAdditiveGenre)
                val resChord = restored.resolvedChordGenre ?: (if (restored.selectedChordGenre == ChordStabGenre.ANY) ChordStabGenre.DUB_TECHNO else restored.selectedChordGenre)
                val resPerc = restored.resolvedPercGenre ?: (if (restored.selectedPercGenre == HandPercGenre.ANY) HandPercGenre.SALSA_CUBANA else restored.selectedPercGenre)
                val resSfx = restored.resolvedSfxGenre ?: (if (restored.selectedSfxGenre == DubSirenGenre.ANY) DubSirenGenre.ROOTS_DUB_SIREN else restored.selectedSfxGenre)
                val resBent = restored.resolvedBentGenre ?: (if (restored.selectedBentGenre == CircuitBentGenre.ANY) CircuitBentGenre.SPEAK_BENT else restored.selectedBentGenre)
                val resHybrid = restored.resolvedHybridGenre ?: (if (restored.selectedHybridGenre == HybridKitGenre.ANY) HybridKitGenre.TRAP_DRILL_HYBRID else restored.selectedHybridGenre)
                val resMembrane = restored.resolvedMembraneGenre ?: (if (restored.selectedMembraneGenre == MembraneDrumGenre.ANY) MembraneDrumGenre.TAIKO_CINEMA else restored.selectedMembraneGenre)
                val resBrass = restored.resolvedBrassGenre ?: (if (restored.selectedBrassGenre == BrassHornGenre.ANY) BrassHornGenre.ORCH_STAB else restored.selectedBrassGenre)
                val resPluck = restored.resolvedPluckGenre ?: (if (restored.selectedPluckGenre == SuperPluckGenre.ANY) SuperPluckGenre.PROG_HOUSE_PLK else restored.selectedPluckGenre)
                val resClubStab = restored.resolvedClubStabGenre ?: (if (restored.selectedClubStabGenre == ClubStabGenre.ANY) ClubStabGenre.HOUSE_90S_M1 else restored.selectedClubStabGenre)
                val resAfricanPerc = restored.resolvedAfricanPercGenre ?: (if (restored.selectedAfricanPercGenre == AfricanPercGenre.ANY) AfricanPercGenre.WEST_AFRICAN_MANDE else restored.selectedAfricanPercGenre)
                val resAsianPerc = restored.resolvedAsianPercGenre ?: (if (restored.selectedAsianPercGenre == AsianPercGenre.ANY) AsianPercGenre.TAIKO_MATSURI else restored.selectedAsianPercGenre)

                if (restored.drumPads.size == 16) drumHistory.push(restored.drumSeedHex, resDrum, restored.drumPads, restored.rootNote, restored.selectedScale)

                _state.update {
                    it.copy(
                        selectedDrumGenre = restored.selectedDrumGenre,
                        resolvedDrumGenre = resDrum,
                        drumSeedHex = restored.drumSeedHex,
                        drumPads = restored.drumPads,
                        selected808Genre = restored.selected808Genre,
                        resolved808Genre = res808,
                        sub808SeedHex = restored.sub808SeedHex,
                        selectedFmGenre = restored.selectedFmGenre,
                        resolvedFmGenre = resFm,
                        fmSeedHex = restored.fmSeedHex,
                        selectedModalGenre = restored.selectedModalGenre,
                        resolvedModalGenre = resModal,
                        modalSeedHex = restored.modalSeedHex,
                        selectedChipGenre = restored.selectedChipGenre,
                        resolvedChipGenre = resChip,
                        chipSeedHex = restored.chipSeedHex,
                        selectedAdditiveGenre = restored.selectedAdditiveGenre,
                        resolvedAdditiveGenre = resAdditive,
                        additiveSeedHex = restored.additiveSeedHex,
                        selectedChordGenre = restored.selectedChordGenre,
                        resolvedChordGenre = resChord,
                        chordSeedHex = restored.chordSeedHex,
                        selectedPercGenre = restored.selectedPercGenre,
                        resolvedPercGenre = resPerc,
                        percSeedHex = restored.percSeedHex,
                        selectedSfxGenre = restored.selectedSfxGenre,
                        resolvedSfxGenre = resSfx,
                        sfxSeedHex = restored.sfxSeedHex,
                        selectedBentGenre = restored.selectedBentGenre,
                        resolvedBentGenre = resBent,
                        bentSeedHex = restored.bentSeedHex,
                        selectedHybridGenre = restored.selectedHybridGenre,
                        resolvedHybridGenre = resHybrid,
                        hybridSeedHex = restored.hybridSeedHex,
                        selectedMembraneGenre = restored.selectedMembraneGenre,
                        resolvedMembraneGenre = resMembrane,
                        membraneSeedHex = restored.membraneSeedHex,
                        selectedBrassGenre = restored.selectedBrassGenre,
                        resolvedBrassGenre = resBrass,
                        brassSeedHex = restored.brassSeedHex,
                        selectedPluckGenre = restored.selectedPluckGenre,
                        resolvedPluckGenre = resPluck,
                        pluckSeedHex = restored.pluckSeedHex,
                        selectedClubStabGenre = restored.selectedClubStabGenre,
                        resolvedClubStabGenre = resClubStab,
                        clubStabSeedHex = restored.clubStabSeedHex,
                        selectedAfricanPercGenre = restored.selectedAfricanPercGenre,
                        resolvedAfricanPercGenre = resAfricanPerc,
                        africanPercSeedHex = restored.africanPercSeedHex,
                        selectedAsianPercGenre = restored.selectedAsianPercGenre,
                        resolvedAsianPercGenre = resAsianPerc,
                        asianPercSeedHex = restored.asianPercSeedHex,
                        selectedScale = restored.selectedScale,
                        groovePreset = restored.groovePreset,
                        grooveBpmOverride = restored.grooveBpmOverride,
                        grooveSwingOverride = restored.grooveSwingOverride,
                        customGrooveSteps = restored.customGrooveSteps,
                        rootNote = restored.rootNote,
                        exportTarget = restored.exportTarget,
                        busFxMode = restored.busFxMode,
                        midiLiveTarget = restored.midiLiveTarget,
                        tailLimitMode = restored.tailLimitMode,
                        dynamicsMode = restored.dynamicsMode,
                        masterColorMode = restored.masterColorMode,
                        orientationMode = restored.orientationMode,
                        targetProject = restored.targetProject,
                        keepLocksOnGenreChange = restored.keepLocksOnGenreChange,
                        autoRollOnGenreChange = restored.autoRollOnGenreChange,
                        asciiTheme = restored.asciiTheme,
                        hapticsEnabled = restored.hapticsEnabled,
                        statusMessage = if (restored.drumPads.size == 16) {
                            "RESTORED VA: ${restored.selectedDrumGenre.shortLabel.uppercase()} #${restored.drumSeedHex}"
                        } else {
                            "READY"
                        }
                    )
                }
                if (restored.midiLiveTarget != UsbMidiLiveTarget.OFF) {
                    midiTrigger.ensureConnected()
                }
                deferredRestoreJob = viewModelScope.launch(Dispatchers.IO) {
                    val def = storage.loadDeferred(stateJson)
                    if (def.sub808Pads.size == 16) sub808History.push(restored.sub808SeedHex, res808, def.sub808Pads, restored.rootNote, restored.selectedScale)
                    if (def.fmPads.size == 16) fmHistory.push(restored.fmSeedHex, resFm, def.fmPads, restored.rootNote, restored.selectedScale)
                    if (def.modalPads.size == 16) modalHistory.push(restored.modalSeedHex, resModal, def.modalPads, restored.rootNote, restored.selectedScale)
                    if (def.chipPads.size == 16) chipHistory.push(restored.chipSeedHex, resChip, def.chipPads, restored.rootNote, restored.selectedScale)
                    if (def.additivePads.size == 16) additiveHistory.push(restored.additiveSeedHex, resAdditive, def.additivePads, restored.rootNote, restored.selectedScale)
                    if (def.chordPads.size == 16) chordHistory.push(restored.chordSeedHex, resChord, def.chordPads, restored.rootNote, restored.selectedScale)
                    if (def.percPads.size == 16) percHistory.push(restored.percSeedHex, resPerc, def.percPads, restored.rootNote, restored.selectedScale)
                    if (def.sfxPads.size == 16) sfxHistory.push(restored.sfxSeedHex, resSfx, def.sfxPads, restored.rootNote, restored.selectedScale)
                    if (def.bentPads.size == 16) bentHistory.push(restored.bentSeedHex, resBent, def.bentPads, restored.rootNote, restored.selectedScale)
                    if (def.hybridPads.size == 16) hybridHistory.push(restored.hybridSeedHex, resHybrid, def.hybridPads, restored.rootNote, restored.selectedScale)
                    if (def.membranePads.size == 16) membraneHistory.push(restored.membraneSeedHex, resMembrane, def.membranePads, restored.rootNote, restored.selectedScale)
                    if (def.brassPads.size == 16) brassHistory.push(restored.brassSeedHex, resBrass, def.brassPads, restored.rootNote, restored.selectedScale)
                    if (def.pluckPads.size == 16) pluckHistory.push(restored.pluckSeedHex, resPluck, def.pluckPads, restored.rootNote, restored.selectedScale)
                    if (def.clubStabPads.size == 16) clubStabHistory.push(restored.clubStabSeedHex, resClubStab, def.clubStabPads, restored.rootNote, restored.selectedScale)
                    if (def.africanPercPads.size == 16) africanPercHistory.push(restored.africanPercSeedHex, resAfricanPerc, def.africanPercPads, restored.rootNote, restored.selectedScale)
                    if (def.asianPercPads.size == 16) asianPercHistory.push(restored.asianPercSeedHex, resAsianPerc, def.asianPercPads, restored.rootNote, restored.selectedScale)
                    _state.update { st ->
                        st.copy(
                            sub808Pads = st.sub808Pads.ifEmpty { def.sub808Pads },
                            fmPads = st.fmPads.ifEmpty { def.fmPads },
                            modalPads = st.modalPads.ifEmpty { def.modalPads },
                            chipPads = st.chipPads.ifEmpty { def.chipPads },
                            additivePads = st.additivePads.ifEmpty { def.additivePads },
                            chordPads = st.chordPads.ifEmpty { def.chordPads },
                            percPads = st.percPads.ifEmpty { def.percPads },
                            sfxPads = st.sfxPads.ifEmpty { def.sfxPads },
                            bentPads = st.bentPads.ifEmpty { def.bentPads },
                            hybridPads = st.hybridPads.ifEmpty { def.hybridPads },
                            membranePads = st.membranePads.ifEmpty { def.membranePads },
                            brassPads = st.brassPads.ifEmpty { def.brassPads },
                            pluckPads = st.pluckPads.ifEmpty { def.pluckPads },
                            clubStabPads = st.clubStabPads.ifEmpty { def.clubStabPads },
                            africanPercPads = st.africanPercPads.ifEmpty { def.africanPercPads },
                            asianPercPads = st.asianPercPads.ifEmpty { def.asianPercPads },
                            collectorBanks = if (st.collectorBanks.size == 1 && st.collectorBanks[0].all { s -> s.isEmptyCollectorSlot() }) {
                                def.collectorBanks.ifEmpty { listOf(emptyCollectorBank()) }
                            } else st.collectorBanks,
                            activeCollectorBankIndex = def.activeCollectorBankIndex.coerceIn(0, (def.collectorBanks.size - 1).coerceAtLeast(0))
                        )
                    }
                }
            }
            // Roll active [VA] tab immediately if storage did not restore one
            if (_state.value.drumPads.size != 16) rollDrumKit(initial = true)
            viewModelScope.launch(Dispatchers.IO) {
                val kits = vaultStorage.listKits()
                _state.update { it.copy(savedKits = kits) }
            }
        }
    }

    private fun persistAsync() {
        persistJob?.cancel()
        persistJob = viewModelScope.launch(Dispatchers.IO) {
            delay(80)
            deferredRestoreJob?.join()
            storage.save(_state.value)
        }
    }

    fun setTab(tabIndex: Int) {
        refreshUsbStatus()
        val requested = tabIndex.coerceIn(0, 20)
        val next = if (requested in setOf(6, 11, 13, 15, 16)) 0 else requested
        if (next in 0..18) {
            lastKitTab = next
        }
        if (!isPadGridTab(next)) {
            stopGroove()
        }
        _state.update { current ->
            val msg = when (next) {
                0 -> "VA: ${current.resolvedDrumGenre.shortLabel.uppercase()} #${current.drumSeedHex}"
                1 -> "808: ${current.resolved808Genre.shortLabel.uppercase()} #${current.sub808SeedHex}"
                2 -> "FM: ${current.resolvedFmGenre.shortLabel.uppercase()} #${current.fmSeedHex}"
                3 -> "MDL: ${current.resolvedModalGenre.shortLabel.uppercase()} #${current.modalSeedHex}"
                4 -> "CHP: ${current.resolvedChipGenre.shortLabel.uppercase()} #${current.chipSeedHex}"
                5 -> "ADD: ${current.resolvedAdditiveGenre.shortLabel.uppercase()} #${current.additiveSeedHex}"
                6 -> "CRD: ${current.resolvedChordGenre.shortLabel.uppercase()} #${current.chordSeedHex}"
                7 -> "LAT: ${current.resolvedPercGenre.shortLabel.uppercase()} #${current.percSeedHex}"
                9 -> "SFX: ${current.resolvedSfxGenre.shortLabel.uppercase()} #${current.sfxSeedHex}"
                10 -> "BNT: ${current.resolvedBentGenre.shortLabel.uppercase()} #${current.bentSeedHex}"
                11 -> "HYB: ${current.resolvedHybridGenre.shortLabel.uppercase()} #${current.hybridSeedHex}"
                12 -> "PRC: ${current.resolvedMembraneGenre.shortLabel.uppercase()} #${current.membraneSeedHex}"
                13 -> "BRS: ${current.resolvedBrassGenre.shortLabel.uppercase()} #${current.brassSeedHex}"
                15 -> "PLK: ${current.resolvedPluckGenre.shortLabel.uppercase()} #${current.pluckSeedHex}"
                16 -> "STB: ${current.resolvedClubStabGenre.shortLabel.uppercase()} #${current.clubStabSeedHex}"
                17 -> "AFR: ${current.resolvedAfricanPercGenre.shortLabel.uppercase()} #${current.africanPercSeedHex}"
                18 -> "ASI: ${current.resolvedAsianPercGenre.shortLabel.uppercase()} #${current.asianPercSeedHex}"
                20 -> {
                    val b = current.activeCollectorBankIndex + 1
                    val filled = current.currentCollectorBank.count { !it.isEmptyCollectorSlot() }
                    "PADS: BANK $b/${current.collectorBanks.size} ($filled/16)"
                }
                else -> current.statusMessage
            }
            current.copy(
                activeTab = next,
                activePadIndices = emptySet(),
                grooveBpmOverride = null,
                customGrooveSteps = null,
                statusMessage = msg
            )
        }
        val pendingRestore = deferredRestoreJob
        if (next != 0 && pendingRestore?.isActive == true) {
            viewModelScope.launch(Dispatchers.Default) {
                pendingRestore.join()
                if (_state.value.activeTab == next) rollIfMissingForTab(next)
            }
        } else {
            rollIfMissingForTab(next)
        }
    }

    private fun rollIfMissingForTab(tab: Int) {
        val st = _state.value
        when (tab) {
            0 -> if (st.drumPads.size != 16) rollDrumKit(initial = true)
            1 -> if (st.sub808Pads.size != 16) roll808Kit(initial = true)
            2 -> if (st.fmPads.size != 16) rollFmKit(initial = true)
            3 -> if (st.modalPads.size != 16) rollModalKit(initial = true)
            4 -> if (st.chipPads.size != 16) rollChipKit(initial = true)
            5 -> if (st.additivePads.size != 16) rollAdditiveKit(initial = true)
            6 -> if (st.chordPads.size != 16) rollChordKit(initial = true)
            7 -> if (st.percPads.size != 16) rollPercKit(initial = true)
            9 -> if (st.sfxPads.size != 16) rollSfxKit(initial = true)
            10 -> if (st.bentPads.size != 16) rollBentKit(initial = true)
            11 -> if (st.hybridPads.size != 16) rollHybridKit(initial = true)
            12 -> if (st.membranePads.size != 16) rollMembraneKit(initial = true)
            13 -> if (st.brassPads.size != 16) rollBrassKit(initial = true)
            15 -> if (st.pluckPads.size != 16) rollPluckKit(initial = true)
            16 -> if (st.clubStabPads.size != 16) rollClubStabKit(initial = true)
            17 -> if (st.africanPercPads.size != 16) rollAfricanPercKit(initial = true)
            18 -> if (st.asianPercPads.size != 16) rollAsianPercKit(initial = true)
        }
    }

    fun resolveActiveGroovePattern(st: GeneratorUiState = _state.value): GroovePattern {
        val base = AsciiGrooveSequencer.patternForPreset(st.groovePreset)?.let { AsciiGrooveSequencer.forEngineLayout(it, st.activeTab) }
            ?: AsciiGrooveSequencer.patternForTab(
                activeTab = st.activeTab,
                drumGenre = st.resolvedDrumGenre,
                fmGenre = st.resolvedFmGenre,
                modalGenre = st.resolvedModalGenre,
                chipGenre = st.resolvedChipGenre,
                additiveGenre = st.resolvedAdditiveGenre,
                chordGenre = st.resolvedChordGenre,
                percGenre = st.resolvedPercGenre,
                sfxGenre = st.resolvedSfxGenre,
                bentGenre = st.resolvedBentGenre,
                hybridGenre = st.resolvedHybridGenre,
                membraneGenre = st.resolvedMembraneGenre,
                brassGenre = st.resolvedBrassGenre,
                pluckGenre = st.resolvedPluckGenre,
                clubStabGenre = st.resolvedClubStabGenre,
                africanPercGenre = st.resolvedAfricanPercGenre,
                asianPercGenre = st.resolvedAsianPercGenre
            )
        val steps = st.customGrooveSteps ?: base.steps
        val swing = st.grooveSwingOverride ?: base.swingPercent
        val name = if (st.customGrooveSteps != null) "CUSTOM" else base.name
        return GroovePattern(name = name, swingPercent = swing, steps = steps)
    }

    fun cycleGroovePreset() {
        val all = GroovePreset.entries
        _state.update { cur ->
            val next = all[(all.indexOf(cur.groovePreset) + 1) % all.size]
            cur.copy(
                groovePreset = next,
                customGrooveSteps = null,
                grooveSwingOverride = null,
                statusMessage = "GROOVE: ${next.label}"
            )
        }
        persistAsync()
    }

    fun cycleGrooveSwing() {
        val presets = listOf(50, 54, 58, 62, 66)
        _state.update { cur ->
            val curSwing = cur.grooveSwingOverride ?: resolveActiveGroovePattern(cur).swingPercent
            val next = presets.firstOrNull { it > curSwing } ?: presets.first()
            cur.copy(grooveSwingOverride = next, statusMessage = "GROOVE SWING: $next%")
        }
        persistAsync()
    }

    fun toggleGrooveGrid() {
        _state.update { cur ->
            val nextShow = !cur.showGrooveGrid
            val seededSteps = cur.customGrooveSteps ?: resolveActiveGroovePattern(cur).steps
            cur.copy(showGrooveGrid = nextShow, customGrooveSteps = if (nextShow) seededSteps else cur.customGrooveSteps)
        }
    }

    fun toggleGrooveGridStep(stepIdx: Int, padIdx: Int) {
        if (stepIdx !in 0..15 || padIdx !in 0..15) return
        _state.update { cur ->
            val currentSteps = cur.customGrooveSteps ?: resolveActiveGroovePattern(cur).steps
            val updated = currentSteps.mapIndexed { s, list ->
                if (s != stepIdx) list
                else if (padIdx in list) list - padIdx
                else (list + padIdx).sorted()
            }
            cur.copy(customGrooveSteps = updated)
        }
        persistAsync()
    }

    fun preparePatternMidiFilename(): String {
        val st = _state.value
        val pat = resolveActiveGroovePattern(st).name.replace(Regex("[^A-Za-z0-9]"), "")
        return "SP404_GROOVE_${pat}_${st.activeBpm}BPM.mid"
    }

    fun writePatternMidiToUri(uri: Uri?) {
        if (uri == null) return
        val st = _state.value
        viewModelScope.launch(Dispatchers.IO) {
            val pat = resolveActiveGroovePattern(st)
            val midiBytes = AsciiGrooveSequencer.exportPatternToMidi(pat, st.activeBpm, st.grooveSwingOverride)
            val res = runCatchingCancellable {
                getApplication<Application>().contentResolver.openOutputStream(uri)?.use { it.write(midiBytes) }
                    ?: throw IllegalStateException("Cannot open MIDI URI")
            }
            _state.update {
                it.copy(
                    statusMessage = res.fold(
                        onSuccess = { "OK: EXPORTED MIDI PATTERN (${st.activeBpm} BPM)" },
                        onFailure = { err -> "ERR: ${err.message ?: "MIDI EXPORT FAIL"}" }
                    )
                )
            }
        }
    }

    fun togglePreviewAudioRouting() {
        val next = if (_state.value.previewAudioRouting == PreviewAudioRouting.PHONE_LOCAL) {
            PreviewAudioRouting.SYSTEM_USB
        } else {
            PreviewAudioRouting.PHONE_LOCAL
        }
        previewPlayer.routingMode = next
        _state.update { it.copy(previewAudioRouting = next, statusMessage = "AUDIO OUT: ${next.label}") }
    }

    // === KIT MORPH / CROSSOVER BLENDER & VAULT BACKUP/RESTORE ===

    fun morphWithVaultKit(kit: SavedUserKit) {
        val current = _state.value
        val tab = current.activeTab
        val basePads = current.activePads
        if (tab !in 0..18 || basePads.size != 16) return

        viewModelScope.launch(Dispatchers.IO) {
            val donorPads = vaultStorage.loadKitPads(kit) ?: return@launch
            if (donorPads.size != 16) return@launch
            // Blend: Pads 0..3 (Lows) from active kit + Pads 4..11 (Tops/Perc) & 12..15 (Melodic) from donor kit
            val morphed = (0 until 16).map { idx ->
                val srcSlot = if (idx < 4) basePads[idx] else donorPads[idx]
                srcSlot.copy(index = idx, kitPad = srcSlot.kitPad.copy(padIndex = idx))
            }
            replaceAllTabPads(tab, morphed, "MORPHED WITH ${kit.name.uppercase()}")
        }
    }

    fun morphWithPrevHistory() {
        val current = _state.value
        val tab = current.activeTab
        val basePads = current.activePads
        if (tab !in 0..18 || basePads.size != 16) return
        val prevPads = when (tab) {
            1 -> sub808History.prevPads()
            2 -> fmHistory.prevPads()
            3 -> modalHistory.prevPads()
            4 -> chipHistory.prevPads()
            5 -> additiveHistory.prevPads()
            6 -> chordHistory.prevPads()
            7 -> percHistory.prevPads()
            9 -> sfxHistory.prevPads()
            10 -> bentHistory.prevPads()
            11 -> hybridHistory.prevPads()
            12 -> membraneHistory.prevPads()
            13 -> brassHistory.prevPads()
            15 -> pluckHistory.prevPads()
            16 -> clubStabHistory.prevPads()
            17 -> africanPercHistory.prevPads()
            18 -> asianPercHistory.prevPads()
            else -> drumHistory.prevPads()
        } ?: return
        val morphed = (0 until 16).map { idx ->
            val srcSlot = if (idx < 4) basePads[idx] else prevPads[idx]
            srcSlot.copy(index = idx, kitPad = srcSlot.kitPad.copy(padIndex = idx))
        }
        replaceAllTabPads(tab, morphed, "MORPHED ACTIVE LOWS + PREV TOPS")
    }

    private fun replaceAllTabPads(tab: Int, pads: List<PadSlotUi>, msg: String) {
        when (tab) {
            1 -> sub808History.updateCurrentPads(pads)
            2 -> fmHistory.updateCurrentPads(pads)
            3 -> modalHistory.updateCurrentPads(pads)
            4 -> chipHistory.updateCurrentPads(pads)
            5 -> additiveHistory.updateCurrentPads(pads)
            6 -> chordHistory.updateCurrentPads(pads)
            7 -> percHistory.updateCurrentPads(pads)
            9 -> sfxHistory.updateCurrentPads(pads)
            10 -> bentHistory.updateCurrentPads(pads)
            11 -> hybridHistory.updateCurrentPads(pads)
            12 -> membraneHistory.updateCurrentPads(pads)
            13 -> brassHistory.updateCurrentPads(pads)
            15 -> pluckHistory.updateCurrentPads(pads)
            16 -> clubStabHistory.updateCurrentPads(pads)
            17 -> africanPercHistory.updateCurrentPads(pads)
            18 -> asianPercHistory.updateCurrentPads(pads)
            else -> drumHistory.updateCurrentPads(pads)
        }
        _state.update { cur ->
            when (tab) {
                1 -> cur.copy(sub808Pads = pads, statusMessage = msg)
                2 -> cur.copy(fmPads = pads, statusMessage = msg)
                3 -> cur.copy(modalPads = pads, statusMessage = msg)
                4 -> cur.copy(chipPads = pads, statusMessage = msg)
                5 -> cur.copy(additivePads = pads, statusMessage = msg)
                6 -> cur.copy(chordPads = pads, statusMessage = msg)
                7 -> cur.copy(percPads = pads, statusMessage = msg)
                9 -> cur.copy(sfxPads = pads, statusMessage = msg)
                10 -> cur.copy(bentPads = pads, statusMessage = msg)
                11 -> cur.copy(hybridPads = pads, statusMessage = msg)
                12 -> cur.copy(membranePads = pads, statusMessage = msg)
                13 -> cur.copy(brassPads = pads, statusMessage = msg)
                15 -> cur.copy(pluckPads = pads, statusMessage = msg)
                16 -> cur.copy(clubStabPads = pads, statusMessage = msg)
                17 -> cur.copy(africanPercPads = pads, statusMessage = msg)
                18 -> cur.copy(asianPercPads = pads, statusMessage = msg)
                20 -> {
                    val banks = cur.collectorBanks.toMutableList()
                    val idx = cur.activeCollectorBankIndex.coerceIn(0, (banks.size - 1).coerceAtLeast(0))
                    if (idx < banks.size) banks[idx] = pads
                    cur.copy(collectorBanks = banks, statusMessage = msg)
                }
                else -> cur.copy(drumPads = pads, statusMessage = msg)
            }
        }
        persistAsync()
    }

    fun writeVaultBackupToUri(uri: Uri?) {
        if (uri == null) return
        viewModelScope.launch(Dispatchers.IO) {
            val res = runCatchingCancellable {
                vaultStorage.exportVaultToZip {
                    getApplication<Application>().contentResolver.openOutputStream(uri)
                        ?: throw IllegalStateException("Cannot open backup URI")
                }
            }
            _state.update {
                it.copy(
                    statusMessage = res.fold(
                        onSuccess = { count -> "OK: BACKED UP $count VAULT KITS" },
                        onFailure = { err -> "ERR: ${err.message ?: "BACKUP FAIL"}" }
                    )
                )
            }
        }
    }

    fun restoreVaultFromUri(uri: Uri?) {
        if (uri == null) return
        viewModelScope.launch(Dispatchers.IO) {
            val res = runCatchingCancellable {
                val inp = getApplication<Application>().contentResolver.openInputStream(uri)
                    ?: throw IllegalStateException("Cannot open restore URI")
                inp.use { vaultStorage.importVaultFromZip(it) }
            }
            val updatedList = vaultStorage.listKits()
            _state.update {
                it.copy(
                    savedKits = updatedList,
                    statusMessage = res.fold(
                        onSuccess = { count -> "OK: RESTORED $count KITS TO VAULT" },
                        onFailure = { err -> "ERR: ${err.message ?: "RESTORE FAIL"}" }
                    )
                )
            }
        }
    }

    fun toggleGroovePlay() {
        if (_state.value.isGroovePlaying) {
            stopGroove()
        } else {
            startGroove()
        }
    }

    fun stopGroove() {
        grooveJob?.cancel()
        grooveJob = null
        previewPlayer.stopGroove()
        midiTrigger.stopMidiClock()
        _state.update { it.copy(isGroovePlaying = false, currentGrooveStep = -1) }
    }

    fun nudgeGrooveBpm() {
        val cur = _state.value.activeBpm
        val next = if (cur >= 175) 75 else cur + 5
        _state.update { it.copy(grooveBpmOverride = next, statusMessage = "GROOVE TEMPO: $next BPM") }
        persistAsync()
    }

    private fun startGroove() {
        grooveJob?.cancel()
        val stInit = _state.value
        if (stInit.midiClockSyncEnabled) {
            midiTrigger.startMidiClock(stInit.activeBpm)
        }
        _state.update { it.copy(isGroovePlaying = true, currentGrooveStep = -1) }
        grooveJob = viewModelScope.launch {
            launch {
                var previousPads: List<PadSlotUi>? = null
                var previousPattern: GroovePattern? = null
                var previousBpm = -1
                var previousColor: MasterColorMode? = null
                state.collect { st ->
                    if (!st.isGroovePlaying) return@collect
                    if (!isPadGridTab(st.activeTab)) {
                        stopGroove()
                        return@collect
                    }
                    val pattern = resolveActiveGroovePattern(st)
                    if (st.activePads !== previousPads || pattern != previousPattern || st.activeBpm != previousBpm || st.masterColorMode != previousColor) {
                        previewPlayer.updateGroove(st.activePads.map { it.kitPad }, pattern, st.activeBpm, allowLive = st.masterColorMode == MasterColorMode.CLEAN)
                        previousPads = st.activePads
                        previousPattern = pattern
                        previousBpm = st.activeBpm
                        previousColor = st.masterColorMode
                    }
                }
            }
            launch {
                previewPlayer.grooveEvent.collect { event ->
                    val st = _state.value
                    if (!st.isGroovePlaying) return@collect
                    if (st.midiClockSyncEnabled) midiTrigger.updateMidiClockBpm(event.bpm)
                    val step = event.step
                    val mask = event.mask
                    val pads = (0 until 16).filter { mask and (1 shl it) != 0 }
                    st.midiLiveTarget.bankIndex?.let { bank ->
                        pads.forEach { pad -> midiTrigger.triggerPad(pad, bank) }
                    }
                    pads.forEach { pad -> flashPad(pad, fromSequencer = true) }
                    _state.update { it.copy(currentGrooveStep = step) }
                }
            }
        }
    }

    fun refreshUsbStatus() {
        powerMonitor.checkConnectedDevices()
        val connected = exporter.findSp404Device() != null
        _state.update { it.copy(usbConnected = connected) }
        if (connected && (_state.value.midiLiveTarget != UsbMidiLiveTarget.OFF || _state.value.midiClockSyncEnabled)) {
            midiTrigger.ensureConnected()
        } else if (!connected) {
            midiTrigger.close()
        }
    }

    fun cycleLiveMacroFilter() {
        val list = LiveMacroFilterPreset.entries
        val cur = _state.value.liveMacroFilter
        val next = list[(list.indexOf(cur) + 1) % list.size]
        previewPlayer.setMacroFilter(next.mode, next.cutoffHz, next.resonanceQ)
        _state.update { it.copy(liveMacroFilter = next, statusMessage = "NATIVE FILTER: ${next.label}") }
    }

    fun toggleMidiClockSync() {
        val next = !_state.value.midiClockSyncEnabled
        if (next) {
            midiTrigger.ensureConnected()
            if (_state.value.isGroovePlaying) {
                midiTrigger.startMidiClock(_state.value.activeBpm)
            }
        } else {
            midiTrigger.stopMidiClock()
        }
        _state.update {
            it.copy(
                midiClockSyncEnabled = next,
                statusMessage = if (next) "USB MIDI CLOCK SYNC: ON (${it.activeBpm} BPM)" else "USB MIDI CLOCK SYNC: OFF"
            )
        }
    }

    fun toggleHardwareBusFx(bus: Sp404FxBus) {
        val next = when (bus) {
            Sp404FxBus.BUS_1 -> !_state.value.hardwareBus1FxOn
            Sp404FxBus.BUS_2 -> !_state.value.hardwareBus2FxOn
            else -> true
        }
        midiTrigger.setBusFxEnabled(bus, next)
        _state.update { st ->
            when (bus) {
                Sp404FxBus.BUS_1 -> st.copy(hardwareBus1FxOn = next, statusMessage = "404 ${bus.shortLabel} FX: ${if (next) "ON" else "BYPASS"}")
                Sp404FxBus.BUS_2 -> st.copy(hardwareBus2FxOn = next, statusMessage = "404 ${bus.shortLabel} FX: ${if (next) "ON" else "BYPASS"}")
                else -> st.copy(statusMessage = "404 ${bus.shortLabel} FX TOGGLED")
            }
        }
    }

    fun sendHardwareBusFxParam(bus: Sp404FxBus, paramIdx: Int, value: Int) {
        midiTrigger.setBusFxParam(bus, paramIdx, value)
        _state.update { it.copy(statusMessage = "404 ${bus.shortLabel} CTRL $paramIdx = ${value.coerceIn(0, 127)}") }
    }

    fun setHardwareBankVolume(bankIdx: Int, level: Int) {
        val clamped = level.coerceIn(0, 127)
        midiTrigger.setBankVolume(bankIdx, clamped)
        _state.update { it.copy(hardwareBankVolume = clamped, statusMessage = "404 BANK ${'A' + bankIdx} VOL = $clamped") }
    }

    fun triggerChromaticNote(note: Int, velocity: Int = 120) {
        midiTrigger.triggerChromatic(note, velocity)
    }

    fun selectHardwareInspectBank(bankChar: Char) {
        if (bankChar in 'A'..'J') {
            _state.update { it.copy(hardwareInspectBank = bankChar) }
        }
    }

    fun scanHardwareBank(bankChar: Char, onNeedUsbPermission: (UsbDevice) -> Unit) {
        val device = exporter.findSp404Device()
        if (device == null) {
            _state.update { it.copy(usbConnected = false, statusMessage = "ERR: SP-404MKII NOT FOUND ON USB") }
            return
        }
        if (!exporter.hasPermission(device)) {
            onNeedUsbPermission(device)
            return
        }
        if (_state.value.isExporting) return
        val proj = _state.value.targetProject
        viewModelScope.launch {
            _state.update { it.copy(isExporting = true, hardwareInspectBank = bankChar, statusMessage = "SCANNING 404 PRJ $proj BANK $bankChar...") }
            val res = exporter.inspectHardwareBank(device, proj, bankChar)
            _state.update { st ->
                res.fold(
                    onSuccess = { list ->
                        val populated = list.count { !it.isEmpty }
                        st.copy(
                            isExporting = false,
                            hardwareInspectBank = bankChar,
                            hardwareInspectResults = list,
                            statusMessage = "404 BANK $bankChar: $populated/16 PADS POPULATED"
                        )
                    },
                    onFailure = { err ->
                        st.copy(isExporting = false, statusMessage = "ERR SCAN: ${err.message ?: "USB FAIL"}")
                    }
                )
            }
        }
    }

    fun pullSp404SmpBankFromTreeUri(treeUri: Uri?, bankChar: Char = _state.value.hardwareInspectBank) {
        if (treeUri == null) {
            _state.update { it.copy(statusMessage = "SP-404 SD PULL CANCELLED") }
            return
        }
        if (smpPullJob?.isActive == true) return
        smpPullJob = viewModelScope.launch(Dispatchers.IO) {
            _state.update { it.copy(statusMessage = "READING BANK $bankChar .SMP FILES...") }
            val res = runCatchingCancellable {
                exporter.pullProjectSmpBankFromTreeUri(treeUri, bankChar)
            }
            val pads = res.getOrNull()
            val nonEmpty = pads?.count { it.pcm.isNotEmpty() } ?: 0
            if (pads == null || nonEmpty == 0) {
                _state.update {
                    it.copy(
                        statusMessage = res.exceptionOrNull()?.message?.let { m -> "ERR: $m" }
                            ?: "NO BANK${(bankChar - 'A') + 1}-XX.SMP FOUND IN FOLDER"
                    )
                }
                return@launch
            }
            val slots = pads.mapIndexed { idx, p -> PadSlotUi(idx, p, isLocked = false) }
            placeSlotsIntoCollectorBank(slots, "PULLED $nonEmpty/16 FROM 404 BANK $bankChar -> [PADS]")
        }
    }

    fun notifyUsbPermissionDenied() {
        _state.update { it.copy(statusMessage = "ERR: USB PERMISSION DENIED") }
    }

    fun dismissPowerWarning() {
        powerMonitor.dismissWarning()
    }

    fun selectDrumGenre(genre: KitFlavor) {
        _state.update { current ->
            val updatedPads = if (current.keepLocksOnGenreChange) current.drumPads else current.drumPads.map { it.copy(isLocked = false) }
            current.copy(selectedDrumGenre = genre, drumPads = updatedPads, grooveBpmOverride = null, statusMessage = "VA GENRE: ${genre.shortLabel.uppercase()}")
        }
        if (_state.value.autoRollOnGenreChange) rollDrumKit() else persistAsync()
    }

    fun select808Genre(genre: Sub808Genre) {
        _state.update { current ->
            val updatedPads = if (current.keepLocksOnGenreChange) current.sub808Pads else current.sub808Pads.map { it.copy(isLocked = false) }
            current.copy(selected808Genre = genre, sub808Pads = updatedPads, grooveBpmOverride = null, statusMessage = "808 GENRE: ${genre.shortLabel.uppercase()}")
        }
        if (_state.value.autoRollOnGenreChange) roll808Kit() else persistAsync()
    }

    fun selectFmGenre(genre: FmDrumGenre) {
        _state.update { current ->
            val updatedPads = if (current.keepLocksOnGenreChange) current.fmPads else current.fmPads.map { it.copy(isLocked = false) }
            current.copy(selectedFmGenre = genre, fmPads = updatedPads, grooveBpmOverride = null, statusMessage = "FM GENRE: ${genre.shortLabel.uppercase()}")
        }
        if (_state.value.autoRollOnGenreChange) rollFmKit() else persistAsync()
    }

    fun selectModalGenre(genre: ModalDrumGenre) {
        _state.update { current ->
            val updatedPads = if (current.keepLocksOnGenreChange) current.modalPads else current.modalPads.map { it.copy(isLocked = false) }
            current.copy(selectedModalGenre = genre, modalPads = updatedPads, grooveBpmOverride = null, statusMessage = "MDL GENRE: ${genre.shortLabel.uppercase()}")
        }
        if (_state.value.autoRollOnGenreChange) rollModalKit() else persistAsync()
    }

    fun selectChipGenre(genre: ChipDrumGenre) {
        _state.update { current ->
            val updatedPads = if (current.keepLocksOnGenreChange) current.chipPads else current.chipPads.map { it.copy(isLocked = false) }
            current.copy(selectedChipGenre = genre, chipPads = updatedPads, grooveBpmOverride = null, statusMessage = "CHP GENRE: ${genre.shortLabel.uppercase()}")
        }
        if (_state.value.autoRollOnGenreChange) rollChipKit() else persistAsync()
    }

    fun selectAdditiveGenre(genre: AdditiveDrumGenre) {
        _state.update { current ->
            val updatedPads = if (current.keepLocksOnGenreChange) current.additivePads else current.additivePads.map { it.copy(isLocked = false) }
            current.copy(selectedAdditiveGenre = genre, additivePads = updatedPads, grooveBpmOverride = null, statusMessage = "ADD GENRE: ${genre.shortLabel.uppercase()}")
        }
        if (_state.value.autoRollOnGenreChange) rollAdditiveKit() else persistAsync()
    }

    fun selectChordGenre(genre: ChordStabGenre) {
        _state.update { current ->
            val updatedPads = if (current.keepLocksOnGenreChange) current.chordPads else current.chordPads.map { it.copy(isLocked = false) }
            current.copy(selectedChordGenre = genre, chordPads = updatedPads, grooveBpmOverride = null, statusMessage = "CRD GENRE: ${genre.shortLabel.uppercase()}")
        }
        if (_state.value.autoRollOnGenreChange) rollChordKit() else persistAsync()
    }

    fun selectPercGenre(genre: HandPercGenre) {
        _state.update { current ->
            val updatedPads = if (current.keepLocksOnGenreChange) current.percPads else current.percPads.map { it.copy(isLocked = false) }
            current.copy(selectedPercGenre = genre, percPads = updatedPads, grooveBpmOverride = null, statusMessage = "LAT GENRE: ${genre.shortLabel.uppercase()}")
        }
        if (_state.value.autoRollOnGenreChange) rollPercKit() else persistAsync()
    }

    fun selectSfxGenre(genre: DubSirenGenre) {
        _state.update { current ->
            val updatedPads = if (current.keepLocksOnGenreChange) current.sfxPads else current.sfxPads.map { it.copy(isLocked = false) }
            current.copy(selectedSfxGenre = genre, sfxPads = updatedPads, grooveBpmOverride = null, statusMessage = "SFX GENRE: ${genre.shortLabel.uppercase()}")
        }
        if (_state.value.autoRollOnGenreChange) rollSfxKit() else persistAsync()
    }

    fun selectBentGenre(genre: CircuitBentGenre) {
        _state.update { current ->
            val updatedPads = if (current.keepLocksOnGenreChange) current.bentPads else current.bentPads.map { it.copy(isLocked = false) }
            current.copy(selectedBentGenre = genre, bentPads = updatedPads, grooveBpmOverride = null, statusMessage = "BNT GENRE: ${genre.shortLabel.uppercase()}")
        }
        if (_state.value.autoRollOnGenreChange) rollBentKit() else persistAsync()
    }

    fun selectHybridGenre(genre: HybridKitGenre) {
        _state.update { current ->
            val updatedPads = if (current.keepLocksOnGenreChange) current.hybridPads else current.hybridPads.map { it.copy(isLocked = false) }
            current.copy(selectedHybridGenre = genre, hybridPads = updatedPads, grooveBpmOverride = null, statusMessage = "HYB GENRE: ${genre.shortLabel.uppercase()}")
        }
        if (_state.value.autoRollOnGenreChange) rollHybridKit() else persistAsync()
    }

    fun selectMembraneGenre(genre: MembraneDrumGenre) {
        _state.update { current ->
            val updatedPads = if (current.keepLocksOnGenreChange) current.membranePads else current.membranePads.map { it.copy(isLocked = false) }
            current.copy(selectedMembraneGenre = genre, membranePads = updatedPads, grooveBpmOverride = null, statusMessage = "PRC GENRE: ${genre.shortLabel.uppercase()}")
        }
        if (_state.value.autoRollOnGenreChange) rollMembraneKit() else persistAsync()
    }

    fun selectBrassGenre(genre: BrassHornGenre) {
        _state.update { current ->
            val updatedPads = if (current.keepLocksOnGenreChange) current.brassPads else current.brassPads.map { it.copy(isLocked = false) }
            current.copy(selectedBrassGenre = genre, brassPads = updatedPads, grooveBpmOverride = null, statusMessage = "BRS GENRE: ${genre.shortLabel.uppercase()}")
        }
        if (_state.value.autoRollOnGenreChange) rollBrassKit() else persistAsync()
    }

    fun selectPluckGenre(genre: SuperPluckGenre) {
        _state.update { current ->
            val updatedPads = if (current.keepLocksOnGenreChange) current.pluckPads else current.pluckPads.map { it.copy(isLocked = false) }
            current.copy(selectedPluckGenre = genre, pluckPads = updatedPads, grooveBpmOverride = null, statusMessage = "PLK GENRE: ${genre.shortLabel.uppercase()}")
        }
        if (_state.value.autoRollOnGenreChange) rollPluckKit() else persistAsync()
    }

    fun selectClubStabGenre(genre: ClubStabGenre) {
        _state.update { current ->
            val updatedPads = if (current.keepLocksOnGenreChange) current.clubStabPads else current.clubStabPads.map { it.copy(isLocked = false) }
            current.copy(selectedClubStabGenre = genre, clubStabPads = updatedPads, grooveBpmOverride = null, statusMessage = "STB GENRE: ${genre.shortLabel.uppercase()}")
        }
        if (_state.value.autoRollOnGenreChange) rollClubStabKit() else persistAsync()
    }

    fun selectAfricanPercGenre(genre: AfricanPercGenre) {
        _state.update { current ->
            val updatedPads = if (current.keepLocksOnGenreChange) current.africanPercPads else current.africanPercPads.map { it.copy(isLocked = false) }
            current.copy(selectedAfricanPercGenre = genre, africanPercPads = updatedPads, grooveBpmOverride = null, statusMessage = "AFR GENRE: ${genre.shortLabel.uppercase()}")
        }
        if (_state.value.autoRollOnGenreChange) rollAfricanPercKit() else persistAsync()
    }

    fun selectAsianPercGenre(genre: AsianPercGenre) {
        _state.update { current ->
            val updatedPads = if (current.keepLocksOnGenreChange) current.asianPercPads else current.asianPercPads.map { it.copy(isLocked = false) }
            current.copy(selectedAsianPercGenre = genre, asianPercPads = updatedPads, grooveBpmOverride = null, statusMessage = "ASI GENRE: ${genre.shortLabel.uppercase()}")
        }
        if (_state.value.autoRollOnGenreChange) rollAsianPercKit() else persistAsync()
    }

    fun selectScale(scale: MusicalScale) {
        _state.update { current ->
            current.copy(selectedScale = scale, statusMessage = "SCALE: ${scale.shortAsciiLabel()}")
        }
        if (_state.value.autoRollOnGenreChange) rollActiveKit() else persistAsync()
    }

    fun cycleRootNote() {
        val nextNote = if (_state.value.rootNote >= 47) 36 else _state.value.rootNote + 1
        _state.update { current ->
            current.copy(
                rootNote = nextNote,
                statusMessage = "KEY: ${Sub808Synth.noteName(nextNote)} (${current.selectedScale.shortAsciiLabel()})"
            )
        }
        if (_state.value.autoRollOnGenreChange) rollActiveKit() else persistAsync()
    }

    fun toggleActivePadLock(padIndex: Int) {
        val tab = _state.value.activeTab.takeIf { isPadGridTab(it) } ?: lastKitTab
        _state.update { current ->
            when (tab) {
                1 -> {
                    val updated = current.sub808Pads.map { if (it.index == padIndex) it.copy(isLocked = !it.isLocked) else it }
                    sub808History.updateCurrentPads(updated)
                    current.copy(sub808Pads = updated, statusMessage = "808 PAD %02d %s (%02d/16 LCK)".format(Locale.ROOT, padIndex + 1, if (updated.getOrNull(padIndex)?.isLocked == true) "LOCKED" else "UNLOCKED", updated.count { it.isLocked }))
                }
                2 -> {
                    val updated = current.fmPads.map { if (it.index == padIndex) it.copy(isLocked = !it.isLocked) else it }
                    fmHistory.updateCurrentPads(updated)
                    current.copy(fmPads = updated, statusMessage = "FM PAD %02d %s (%02d/16 LCK)".format(Locale.ROOT, padIndex + 1, if (updated.getOrNull(padIndex)?.isLocked == true) "LOCKED" else "UNLOCKED", updated.count { it.isLocked }))
                }
                3 -> {
                    val updated = current.modalPads.map { if (it.index == padIndex) it.copy(isLocked = !it.isLocked) else it }
                    modalHistory.updateCurrentPads(updated)
                    current.copy(modalPads = updated, statusMessage = "MDL PAD %02d %s (%02d/16 LCK)".format(Locale.ROOT, padIndex + 1, if (updated.getOrNull(padIndex)?.isLocked == true) "LOCKED" else "UNLOCKED", updated.count { it.isLocked }))
                }
                4 -> {
                    val updated = current.chipPads.map { if (it.index == padIndex) it.copy(isLocked = !it.isLocked) else it }
                    chipHistory.updateCurrentPads(updated)
                    current.copy(chipPads = updated, statusMessage = "CHP PAD %02d %s (%02d/16 LCK)".format(Locale.ROOT, padIndex + 1, if (updated.getOrNull(padIndex)?.isLocked == true) "LOCKED" else "UNLOCKED", updated.count { it.isLocked }))
                }
                5 -> {
                    val updated = current.additivePads.map { if (it.index == padIndex) it.copy(isLocked = !it.isLocked) else it }
                    additiveHistory.updateCurrentPads(updated)
                    current.copy(additivePads = updated, statusMessage = "ADD PAD %02d %s (%02d/16 LCK)".format(Locale.ROOT, padIndex + 1, if (updated.getOrNull(padIndex)?.isLocked == true) "LOCKED" else "UNLOCKED", updated.count { it.isLocked }))
                }
                6 -> {
                    val updated = current.chordPads.map { if (it.index == padIndex) it.copy(isLocked = !it.isLocked) else it }
                    chordHistory.updateCurrentPads(updated)
                    current.copy(chordPads = updated, statusMessage = "CRD PAD %02d %s (%02d/16 LCK)".format(Locale.ROOT, padIndex + 1, if (updated.getOrNull(padIndex)?.isLocked == true) "LOCKED" else "UNLOCKED", updated.count { it.isLocked }))
                }
                7 -> {
                    val updated = current.percPads.map { if (it.index == padIndex) it.copy(isLocked = !it.isLocked) else it }
                    percHistory.updateCurrentPads(updated)
                    current.copy(percPads = updated, statusMessage = "LAT PAD %02d %s (%02d/16 LCK)".format(Locale.ROOT, padIndex + 1, if (updated.getOrNull(padIndex)?.isLocked == true) "LOCKED" else "UNLOCKED", updated.count { it.isLocked }))
                }
                9 -> {
                    val updated = current.sfxPads.map { if (it.index == padIndex) it.copy(isLocked = !it.isLocked) else it }
                    sfxHistory.updateCurrentPads(updated)
                    current.copy(sfxPads = updated, statusMessage = "SFX PAD %02d %s (%02d/16 LCK)".format(Locale.ROOT, padIndex + 1, if (updated.getOrNull(padIndex)?.isLocked == true) "LOCKED" else "UNLOCKED", updated.count { it.isLocked }))
                }
                10 -> {
                    val updated = current.bentPads.map { if (it.index == padIndex) it.copy(isLocked = !it.isLocked) else it }
                    bentHistory.updateCurrentPads(updated)
                    current.copy(bentPads = updated, statusMessage = "BNT PAD %02d %s (%02d/16 LCK)".format(Locale.ROOT, padIndex + 1, if (updated.getOrNull(padIndex)?.isLocked == true) "LOCKED" else "UNLOCKED", updated.count { it.isLocked }))
                }
                11 -> {
                    val updated = current.hybridPads.map { if (it.index == padIndex) it.copy(isLocked = !it.isLocked) else it }
                    hybridHistory.updateCurrentPads(updated)
                    current.copy(hybridPads = updated, statusMessage = "HYB PAD %02d %s (%02d/16 LCK)".format(Locale.ROOT, padIndex + 1, if (updated.getOrNull(padIndex)?.isLocked == true) "LOCKED" else "UNLOCKED", updated.count { it.isLocked }))
                }
                12 -> {
                    val updated = current.membranePads.map { if (it.index == padIndex) it.copy(isLocked = !it.isLocked) else it }
                    membraneHistory.updateCurrentPads(updated)
                    current.copy(membranePads = updated, statusMessage = "PRC PAD %02d %s (%02d/16 LCK)".format(Locale.ROOT, padIndex + 1, if (updated.getOrNull(padIndex)?.isLocked == true) "LOCKED" else "UNLOCKED", updated.count { it.isLocked }))
                }
                13 -> {
                    val updated = current.brassPads.map { if (it.index == padIndex) it.copy(isLocked = !it.isLocked) else it }
                    brassHistory.updateCurrentPads(updated)
                    current.copy(brassPads = updated, statusMessage = "BRS PAD %02d %s (%02d/16 LCK)".format(Locale.ROOT, padIndex + 1, if (updated.getOrNull(padIndex)?.isLocked == true) "LOCKED" else "UNLOCKED", updated.count { it.isLocked }))
                }
                15 -> {
                    val updated = current.pluckPads.map { if (it.index == padIndex) it.copy(isLocked = !it.isLocked) else it }
                    pluckHistory.updateCurrentPads(updated)
                    current.copy(pluckPads = updated, statusMessage = "PLK PAD %02d %s (%02d/16 LCK)".format(Locale.ROOT, padIndex + 1, if (updated.getOrNull(padIndex)?.isLocked == true) "LOCKED" else "UNLOCKED", updated.count { it.isLocked }))
                }
                16 -> {
                    val updated = current.clubStabPads.map { if (it.index == padIndex) it.copy(isLocked = !it.isLocked) else it }
                    clubStabHistory.updateCurrentPads(updated)
                    current.copy(clubStabPads = updated, statusMessage = "STB PAD %02d %s (%02d/16 LCK)".format(Locale.ROOT, padIndex + 1, if (updated.getOrNull(padIndex)?.isLocked == true) "LOCKED" else "UNLOCKED", updated.count { it.isLocked }))
                }
                17 -> {
                    val updated = current.africanPercPads.map { if (it.index == padIndex) it.copy(isLocked = !it.isLocked) else it }
                    africanPercHistory.updateCurrentPads(updated)
                    current.copy(africanPercPads = updated, statusMessage = "AFR PAD %02d %s (%02d/16 LCK)".format(Locale.ROOT, padIndex + 1, if (updated.getOrNull(padIndex)?.isLocked == true) "LOCKED" else "UNLOCKED", updated.count { it.isLocked }))
                }
                18 -> {
                    val updated = current.asianPercPads.map { if (it.index == padIndex) it.copy(isLocked = !it.isLocked) else it }
                    asianPercHistory.updateCurrentPads(updated)
                    current.copy(asianPercPads = updated, statusMessage = "ASI PAD %02d %s (%02d/16 LCK)".format(Locale.ROOT, padIndex + 1, if (updated.getOrNull(padIndex)?.isLocked == true) "LOCKED" else "UNLOCKED", updated.count { it.isLocked }))
                }
                20 -> {
                    val banks = current.collectorBanks.toMutableList()
                    val bIdx = current.activeCollectorBankIndex.coerceIn(0, (banks.size - 1).coerceAtLeast(0))
                    val bank = banks.getOrNull(bIdx) ?: emptyCollectorBank()
                    if (bank.getOrNull(padIndex)?.isEmptyCollectorSlot() == true) {
                        current.copy(statusMessage = "PADS B${bIdx + 1} PAD %02d EMPTY".format(Locale.ROOT, padIndex + 1))
                    } else {
                        val updated = bank.map { if (it.index == padIndex) it.copy(isLocked = !it.isLocked) else it }
                        if (bIdx < banks.size) banks[bIdx] = updated
                        current.copy(collectorBanks = banks, statusMessage = "PADS B${bIdx + 1} PAD %02d %s".format(Locale.ROOT, padIndex + 1, if (updated.getOrNull(padIndex)?.isLocked == true) "LOCKED" else "UNLOCKED"))
                    }
                }
                else -> {
                    val updated = current.drumPads.map { if (it.index == padIndex) it.copy(isLocked = !it.isLocked) else it }
                    drumHistory.updateCurrentPads(updated)
                    current.copy(drumPads = updated, statusMessage = "VA PAD %02d %s (%02d/16 LCK)".format(Locale.ROOT, padIndex + 1, if (updated.getOrNull(padIndex)?.isLocked == true) "LOCKED" else "UNLOCKED", updated.count { it.isLocked }))
                }
            }
        }
        persistAsync()
    }

    fun unlockAllPads() {
        _state.update { current ->
            val u0 = current.drumPads.map { it.copy(isLocked = false) }
            val u1 = current.sub808Pads.map { it.copy(isLocked = false) }
            val u2 = current.fmPads.map { it.copy(isLocked = false) }
            val u3 = current.modalPads.map { it.copy(isLocked = false) }
            val u4 = current.chipPads.map { it.copy(isLocked = false) }
            val u5 = current.additivePads.map { it.copy(isLocked = false) }
            val u6 = current.chordPads.map { it.copy(isLocked = false) }
            val u7 = current.percPads.map { it.copy(isLocked = false) }
            val u9 = current.sfxPads.map { it.copy(isLocked = false) }
            val u10 = current.bentPads.map { it.copy(isLocked = false) }
            val u11 = current.hybridPads.map { it.copy(isLocked = false) }
            val u12 = current.membranePads.map { it.copy(isLocked = false) }
            val u13 = current.brassPads.map { it.copy(isLocked = false) }
            val u15 = current.pluckPads.map { it.copy(isLocked = false) }
            val u16 = current.clubStabPads.map { it.copy(isLocked = false) }
            val u17 = current.africanPercPads.map { it.copy(isLocked = false) }
            val u18 = current.asianPercPads.map { it.copy(isLocked = false) }
            drumHistory.updateCurrentPads(u0)
            sub808History.updateCurrentPads(u1)
            fmHistory.updateCurrentPads(u2)
            modalHistory.updateCurrentPads(u3)
            chipHistory.updateCurrentPads(u4)
            additiveHistory.updateCurrentPads(u5)
            chordHistory.updateCurrentPads(u6)
            percHistory.updateCurrentPads(u7)
            sfxHistory.updateCurrentPads(u9)
            bentHistory.updateCurrentPads(u10)
            hybridHistory.updateCurrentPads(u11)
            membraneHistory.updateCurrentPads(u12)
            brassHistory.updateCurrentPads(u13)
            pluckHistory.updateCurrentPads(u15)
            clubStabHistory.updateCurrentPads(u16)
            africanPercHistory.updateCurrentPads(u17)
            asianPercHistory.updateCurrentPads(u18)
            current.copy(
                drumPads = u0,
                sub808Pads = u1,
                fmPads = u2,
                modalPads = u3,
                chipPads = u4,
                additivePads = u5,
                chordPads = u6,
                percPads = u7,
                sfxPads = u9,
                bentPads = u10,
                hybridPads = u11,
                membranePads = u12,
                brassPads = u13,
                pluckPads = u15,
                clubStabPads = u16,
                africanPercPads = u17,
                asianPercPads = u18,
                statusMessage = "ALL PADS UNLOCKED (ALL 19 KITS)"
            )
        }
        persistAsync()
    }

    /**
     * Copies a source pad from any synthesis engine (tabs 0..18) into the first available
     * empty slot in [PADS] (tab 20), auto-creates a fresh 16-pad bank whenever a bank fills up,
     * and unlocks the source pad in the active synthesis engine.
     */
    fun dropPadToCollector(sourcePadIndex: Int) {
        val snap = _state.value
        val tab = snap.activeTab
        if (tab !in 0..18) return
        val sourceSlot = snap.activePads.getOrNull(sourcePadIndex) ?: return
        if (sourceSlot.isEmptyCollectorSlot()) return

        _state.update { current ->
            val currentTab = current.activeTab
            if (currentTab !in 0..18) return@update current
            val src = current.activePads.getOrNull(sourcePadIndex) ?: return@update current
            if (src.isEmptyCollectorSlot()) return@update current

            val banks = current.collectorBanks.ifEmpty { listOf(emptyCollectorBank()) }.toMutableList()
            val curBankIdx = current.activeCollectorBankIndex.coerceIn(0, banks.lastIndex)

            // Prefer the active bank if it still has an empty slot, otherwise find the first bank with space or append a new bank.
            var targetBankIdx = if (banks[curBankIdx].any { it.isEmptyCollectorSlot() }) {
                curBankIdx
            } else {
                banks.indexOfFirst { bank -> bank.any { it.isEmptyCollectorSlot() } }
            }
            if (targetBankIdx < 0) {
                banks.add(emptyCollectorBank())
                targetBankIdx = banks.lastIndex
            }

            val targetBank = banks[targetBankIdx].toMutableList()
            val targetPadIdx = targetBank.indexOfFirst { it.isEmptyCollectorSlot() }
            if (targetPadIdx < 0) return@update current

            val copiedPad = src.kitPad.copy(
                padIndex = targetPadIdx,
                pcm = src.kitPad.pcm.copyOf()
            )
            targetBank[targetPadIdx] = PadSlotUi(
                index = targetPadIdx,
                kitPad = copiedPad,
                isLocked = false
            )
            banks[targetBankIdx] = targetBank

            val filledCount = targetBank.count { !it.isEmptyCollectorSlot() }
            var createdNewBank = false
            if (filledCount == 16 && banks.none { bank -> bank.any { it.isEmptyCollectorSlot() } }) {
                banks.add(emptyCollectorBank())
                createdNewBank = true
            }

            val unlockedState = withUnlockedSourcePad(current, currentTab, sourcePadIndex)
            val srcName = src.kitPad.name.uppercase().take(12)
            val bankNote = if (createdNewBank) " • +B${banks.size} READY" else ""
            unlockedState.copy(
                collectorBanks = banks,
                activeCollectorBankIndex = targetBankIdx,
                statusMessage = "ADD $srcName -> [PADS] B${targetBankIdx + 1} #%02d (%02d/16$bankNote) [SRC UNLOCKED]".format(
                    Locale.ROOT,
                    targetPadIdx + 1,
                    filledCount
                )
            )
        }
        persistAsync()
    }

    private fun withUnlockedSourcePad(current: GeneratorUiState, tab: Int, padIndex: Int): GeneratorUiState {
        fun List<PadSlotUi>.unlockPad(): List<PadSlotUi> =
            map { if (it.index == padIndex && it.isLocked) it.copy(isLocked = false) else it }

        return when (tab) {
            1 -> current.sub808Pads.unlockPad().also { sub808History.updateCurrentPads(it) }.let { current.copy(sub808Pads = it) }
            2 -> current.fmPads.unlockPad().also { fmHistory.updateCurrentPads(it) }.let { current.copy(fmPads = it) }
            3 -> current.modalPads.unlockPad().also { modalHistory.updateCurrentPads(it) }.let { current.copy(modalPads = it) }
            4 -> current.chipPads.unlockPad().also { chipHistory.updateCurrentPads(it) }.let { current.copy(chipPads = it) }
            5 -> current.additivePads.unlockPad().also { additiveHistory.updateCurrentPads(it) }.let { current.copy(additivePads = it) }
            6 -> current.chordPads.unlockPad().also { chordHistory.updateCurrentPads(it) }.let { current.copy(chordPads = it) }
            7 -> current.percPads.unlockPad().also { percHistory.updateCurrentPads(it) }.let { current.copy(percPads = it) }
            9 -> current.sfxPads.unlockPad().also { sfxHistory.updateCurrentPads(it) }.let { current.copy(sfxPads = it) }
            10 -> current.bentPads.unlockPad().also { bentHistory.updateCurrentPads(it) }.let { current.copy(bentPads = it) }
            11 -> current.hybridPads.unlockPad().also { hybridHistory.updateCurrentPads(it) }.let { current.copy(hybridPads = it) }
            12 -> current.membranePads.unlockPad().also { membraneHistory.updateCurrentPads(it) }.let { current.copy(membranePads = it) }
            13 -> current.brassPads.unlockPad().also { brassHistory.updateCurrentPads(it) }.let { current.copy(brassPads = it) }
            15 -> current.pluckPads.unlockPad().also { pluckHistory.updateCurrentPads(it) }.let { current.copy(pluckPads = it) }
            16 -> current.clubStabPads.unlockPad().also { clubStabHistory.updateCurrentPads(it) }.let { current.copy(clubStabPads = it) }
            17 -> current.africanPercPads.unlockPad().also { africanPercHistory.updateCurrentPads(it) }.let { current.copy(africanPercPads = it) }
            18 -> current.asianPercPads.unlockPad().also { asianPercHistory.updateCurrentPads(it) }.let { current.copy(asianPercPads = it) }
            else -> current.drumPads.unlockPad().also { drumHistory.updateCurrentPads(it) }.let { current.copy(drumPads = it) }
        }
    }

    fun selectCollectorBank(bankIndex: Int) {
        _state.update { current ->
            val banks = current.collectorBanks.ifEmpty { listOf(emptyCollectorBank()) }
            val clamped = bankIndex.coerceIn(0, banks.lastIndex)
            val filled = banks[clamped].count { !it.isEmptyCollectorSlot() }
            current.copy(
                collectorBanks = banks,
                activeCollectorBankIndex = clamped,
                statusMessage = "[PADS] BANK ${clamped + 1}/${banks.size} ($filled/16 PADS)"
            )
        }
        persistAsync()
    }

    fun cycleCollectorBank() {
        val current = _state.value
        val count = current.collectorBanks.size.coerceAtLeast(1)
        val next = (current.activeCollectorBankIndex + 1) % count
        selectCollectorBank(next)
    }

    fun clearCollectorBank(bankIndex: Int = _state.value.activeCollectorBankIndex) {
        cleanCollectorBanks(setOf(bankIndex), statusOverride = "CLEANED [PADS] BANK ${bankIndex + 1}")
    }

    /**
     * Resets the specified exported/cleared [PADS] banks back to empty slots and removes
     * redundant trailing empty banks while keeping at least one 16-pad bank.
     */
    private fun cleanCollectorBanks(
        bankIndices: Set<Int>,
        statusOverride: String? = null,
        exported: List<Pair<Int, List<KitPad>>>? = null
    ) {
        if (bankIndices.isEmpty()) return
        tweakJob?.cancel()
        _state.update { current ->
            val eligible = if (exported == null) bankIndices else exported.mapNotNull { (index, pads) ->
                index.takeIf { current.collectorBanks.getOrNull(index)?.map { it.kitPad } == pads }
            }.toSet()
            if (eligible.isEmpty()) {
                return@update if (statusOverride == null) current else current.copy(statusMessage = statusOverride)
            }
            val updatedBanks = current.collectorBanks.ifEmpty { listOf(emptyCollectorBank()) }.mapIndexed { idx, bank ->
                if (idx in eligible) emptyCollectorBank() else bank
            }.toMutableList()

            while (updatedBanks.size > 1 && updatedBanks.last().all { it.isEmptyCollectorSlot() }) {
                updatedBanks.removeAt(updatedBanks.lastIndex)
            }

            // Preserve queued BatchBankEntry snapshots (deep-copied PCM) while clearing stale bank index refs.
            val nextQueue = current.batchQueue.mapValues { (_, entry) ->
                val srcIdx = entry.sourceCollectorBankIndex
                if (srcIdx != null && (srcIdx in eligible || srcIdx > updatedBanks.lastIndex)) {
                    entry.copy(sourceCollectorBankIndex = null)
                } else {
                    entry
                }
            }.toSortedMap()

            val nextActive = current.activeCollectorBankIndex.coerceIn(0, updatedBanks.lastIndex)
            current.copy(
                collectorBanks = updatedBanks,
                activeCollectorBankIndex = nextActive,
                batchQueue = nextQueue,
                statusMessage = statusOverride ?: current.statusMessage
            )
        }
        persistAsync()
    }

    private fun batchCollectorSnapshots(entries: Collection<BatchBankEntry>): List<Pair<Int, List<KitPad>>> =
        entries.mapNotNull { entry -> entry.sourceCollectorBankIndex?.let { it to entry.pads } }

    private fun cleanExportedCollectorBanks(
        exported: List<Pair<Int, List<KitPad>>>,
        status: String? = null
    ) {
        cleanCollectorBanks(exported.map { it.first }.toSet(), status, exported)
    }

    private fun placeSlotsIntoCollectorBank(slots: List<PadSlotUi>, statusMessage: String) {
        _state.update { current ->
            val banks = current.collectorBanks.ifEmpty { listOf(emptyCollectorBank()) }.toMutableList()
            val targetIdx = if (banks[current.activeCollectorBankIndex].all { it.isEmptyCollectorSlot() }) {
                current.activeCollectorBankIndex
            } else {
                val emptyIdx = banks.indexOfFirst { b -> b.all { it.isEmptyCollectorSlot() } }
                if (emptyIdx >= 0) emptyIdx else {
                    banks.add(emptyCollectorBank())
                    banks.lastIndex
                }
            }
            banks[targetIdx] = slots.take(16).mapIndexed { i, slot ->
                slot.copy(index = i, kitPad = slot.kitPad.copy(padIndex = i))
            }.let { list ->
                if (list.size == 16) list else list + (list.size until 16).map { idx ->
                    PadSlotUi(idx, KitPad(idx, "---", ShortArray(0)))
                }
            }
            lastKitTab = 20
            current.copy(
                activeTab = 20,
                collectorBanks = banks,
                activeCollectorBankIndex = targetIdx,
                selectedPadIndex = 0,
                statusMessage = statusMessage
            )
        }
        persistAsync()
    }

    fun previewBlendedPad(transientPad: KitPad, bodyPad: KitPad, config: PadBlendConfig) {
        viewModelScope.launch(Dispatchers.Default) {
            val blended = PadBlender.blendPads(transientPad, bodyPad, config, padIndex = 0)
            if (blended.pcm.isNotEmpty()) {
                previewPlayer.playPad(blended, token = 999, allowLive = false)
            }
        }
    }

    fun commitBlendedPad(
        transientPad: KitPad,
        bodyPad: KitPad,
        targetSlotIndex: Int,
        config: PadBlendConfig,
        customName: String = ""
    ) {
        val slotIdx = targetSlotIndex.coerceIn(0, 15)
        val snapshot = _state.value
        val bankIdx = snapshot.activeCollectorBankIndex
        val target = snapshot.collectorBanks.getOrNull(bankIdx)?.getOrNull(slotIdx) ?: return
        viewModelScope.launch(Dispatchers.Default) {
            val blended = PadBlender.blendPads(
                transientSource = transientPad,
                bodySource = bodyPad,
                config = config,
                padIndex = slotIdx,
                name = customName.trim().ifEmpty { null }
            )
            _state.update { current ->
                val banks = current.collectorBanks.ifEmpty { listOf(emptyCollectorBank()) }.toMutableList()
                if (banks.getOrNull(bankIdx)?.getOrNull(slotIdx) !== target) {
                    return@update current.copy(statusMessage = "ERR: BLEND TARGET CHANGED")
                }
                val updatedBank = banks[bankIdx].mapIndexed { idx, s ->
                    if (idx == slotIdx) PadSlotUi(idx, blended.copy(padIndex = idx), isLocked = false) else s
                }
                banks[bankIdx] = updatedBank
                current.copy(
                    collectorBanks = banks,
                    selectedPadIndex = slotIdx,
                    statusMessage = "BLENDED [${blended.name.uppercase()}] -> B${bankIdx + 1} PAD ${slotIdx + 1}"
                )
            }
            previewPlayer.playPad(blended, token = slotIdx, allowLive = false)
            persistAsync()
        }
    }

    fun importAudioSampleUri(uri: Uri?, displayName: String = "SAMPLE") {
        if (uri == null) {
            _state.update { it.copy(statusMessage = "SAMPLE IMPORT CANCELLED") }
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            _state.update { it.copy(statusMessage = "DECODING $displayName...") }
            val result = AudioDecoder.decode(getApplication(), uri)
            val decoded = result.getOrNull()
            if (decoded == null) {
                _state.update {
                    it.copy(
                        statusMessage = "ERR IMPORT: ${result.exceptionOrNull()?.message ?: "DECODE FAILED"}"
                    )
                }
                return@launch
            }
            val bpmEst = AudioDecoder.estimateBpm(decoded.pcmData, decoded.channels, decoded.sampleRate)
            _state.update {
                it.copy(
                    showSampleChopModal = true,
                    importedSampleName = displayName,
                    importedSampleAudio = decoded,
                    importedEstimatedBpm = bpmEst,
                    statusMessage = "LOADED ${displayName.uppercase()} (${decoded.durationMs}ms${bpmEst?.let { b -> " ~${b.roundToInt()}BPM" } ?: ""})"
                )
            }
        }
    }

    fun commitChoppedSampleToCollector(
        mode: ChopMode,
        sensitivity: Float,
        pitchSemitones: Float,
        colorMode: MasterColorMode,
        chokeGroup: Int,
        applyEstimatedBpm: Boolean
    ) {
        val decoded = _state.value.importedSampleAudio ?: return
        val name = _state.value.importedSampleName.ifBlank { "SMP" }
        val estBpm = _state.value.importedEstimatedBpm
        viewModelScope.launch(Dispatchers.Default) {
            val pads = SampleSlicer.sliceIntoPads(
                decoded = decoded,
                baseName = name,
                mode = mode,
                sensitivity = sensitivity,
                pitchSemitones = pitchSemitones,
                colorMode = colorMode,
                chokeGroup = chokeGroup
            )
            if (pads.isEmpty()) {
                _state.update { it.copy(statusMessage = "ERR: NO AUDIO SLICES PRODUCED") }
                return@launch
            }
            val slots = (0 until 16).map { idx ->
                val p = pads.getOrNull(idx) ?: KitPad(idx, "---", ShortArray(0))
                PadSlotUi(idx, p.copy(padIndex = idx), isLocked = false)
            }
            placeSlotsIntoCollectorBank(slots, "CHOPPED ${pads.size} PADS (${mode.label}) -> [PADS]")
            _state.update {
                it.copy(
                    showSampleChopModal = false,
                    importedSampleAudio = null,
                    grooveBpmOverride = if (applyEstimatedBpm && estBpm != null) estBpm.roundToInt().coerceIn(60, 200) else it.grooveBpmOverride
                )
            }
        }
    }

    fun dismissSampleChopModal() {
        _state.update { it.copy(showSampleChopModal = false, importedSampleAudio = null) }
    }

    fun rollActiveKit() {
        val targetTab = _state.value.activeTab.takeIf { it in 0..18 } ?: lastKitTab
        when (targetTab) {
            1 -> roll808Kit(initial = false)
            2 -> rollFmKit(initial = false)
            3 -> rollModalKit(initial = false)
            4 -> rollChipKit(initial = false)
            5 -> rollAdditiveKit(initial = false)
            6 -> rollChordKit(initial = false)
            7 -> rollPercKit(initial = false)
            9 -> rollSfxKit(initial = false)
            10 -> rollBentKit(initial = false)
            11 -> rollHybridKit(initial = false)
            12 -> rollMembraneKit(initial = false)
            13 -> rollBrassKit(initial = false)
            15 -> rollPluckKit(initial = false)
            16 -> rollClubStabKit(initial = false)
            17 -> rollAfricanPercKit(initial = false)
            18 -> rollAsianPercKit(initial = false)
            else -> rollDrumKit(initial = false)
        }
    }

    fun rollDrumKit(initial: Boolean = false) {
        drumRollJob?.cancel()
        drumRollJob = viewModelScope.launch(Dispatchers.Default) {
            val current = _state.value
            val seedInt = Random.nextInt(0x1000, 0x10000)
            val seedHex = "%04X".format(Locale.ROOT, seedInt)
            val seededRandom = Random(seedInt)

            val unlocked = if (initial || current.drumPads.isEmpty()) {
                Sub808KitGenerator.ALL_PADS
            } else {
                current.drumPads.filter { !it.isLocked }.map { it.index }.toSet()
            }
            val resolvedGenre = KitGenerator.resolveFlavor(current.selectedDrumGenre, Random(seedInt xor 0x404B00))
            val renderPads = emptySet<Int>()
            val rawGenerated = KitGenerator.generateRandomKit(resolvedGenre, current.rootNote, current.selectedScale, seededRandom, renderPads) { ensureActive() }
            val shapedGenerated = KitShaper.shapeKit(rawGenerated, current.dynamicsMode, current.tailLimitMode, seedInt, current.masterColorMode, unlocked) { ensureActive() }
            ensureActive()
            withContext(Dispatchers.Main.immediate) {

                val livePads = _state.value.drumPads
                val mergedPads = mergeRolledPads(livePads, shapedGenerated, unlocked, initial)
                val (canPrev, canNext) = drumHistory.push(seedHex, resolvedGenre, mergedPads, current.rootNote, current.selectedScale)
                _state.update { st ->
                    st.copy(
                        resolvedDrumGenre = resolvedGenre,
                        drumSeedHex = seedHex,
                        drumPads = mergedPads,
                        canPrevDrumKit = canPrev,
                        canNextDrumKit = canNext,
                        statusMessage = if (st.activeTab == 0) "VA: ${resolvedGenre.shortLabel.uppercase()} #$seedHex (${Sub808Synth.noteName(current.rootNote)}) [${mergedPads.count { pad -> pad.isLocked }} LCK]" else st.statusMessage
                    )
                }
            }
            persistAsync()
        }
    }

    fun roll808Kit(initial: Boolean = false) {
        sub808RollJob?.cancel()
        sub808RollJob = viewModelScope.launch(Dispatchers.Default) {
            val generationStarted = System.nanoTime()
            val current = _state.value
            val seedInt = Random.nextInt(0x1000, 0x10000)
            val seedHex = "%04X".format(Locale.ROOT, seedInt)
            val seededRandom = Random(seedInt)

            val unlocked = if (initial || current.sub808Pads.isEmpty()) {
                Sub808KitGenerator.ALL_PADS
            } else {
                current.sub808Pads.filter { !it.isLocked }.map { it.index }.toSet()
            }
            val resolvedGenre = Sub808Synth.resolveGenre(current.selected808Genre, Random(seedInt xor 0x404B00))
            val renderPads = emptySet<Int>()
            val rawGenerated = Sub808KitGenerator.generateRandom808Kit(resolvedGenre, current.rootNote, current.selectedScale, seededRandom, renderPads) { ensureActive() }
            val shapedGenerated = KitShaper.shapeKit(rawGenerated, current.dynamicsMode, current.tailLimitMode, seedInt, current.masterColorMode, unlocked) { ensureActive() }
            ensureActive()
            withContext(Dispatchers.Main.immediate) {

                val livePads = _state.value.sub808Pads
                val merged = mergeRolledPads(livePads, shapedGenerated, unlocked, initial)

                android.util.Log.d("404BOOM_GENERATION", "808 kit ms=" + (System.nanoTime() - generationStarted) / 1_000_000 + " genre=" + resolvedGenre.name)
                val (canPrev, canNext) = sub808History.push(seedHex, resolvedGenre, merged, current.rootNote, current.selectedScale)
                _state.update {
                    it.copy(
                        resolved808Genre = resolvedGenre,
                        sub808SeedHex = seedHex,
                        sub808Pads = merged,
                        canPrev808Kit = canPrev,
                        canNext808Kit = canNext,
                        statusMessage = if (it.activeTab == 1) "808: ${resolvedGenre.shortLabel.uppercase()} #$seedHex (${Sub808Synth.noteName(current.rootNote)}) [${merged.count { p -> p.isLocked }} LCK]" else it.statusMessage
                    )
                }
            }
            persistAsync()
        }
    }

    fun rollFmKit(initial: Boolean = false) {
        fmRollJob?.cancel()
        fmRollJob = viewModelScope.launch(Dispatchers.Default) {
            val current = _state.value
            val seedInt = Random.nextInt(0x1000, 0x10000)
            val seedHex = "%04X".format(Locale.ROOT, seedInt)
            val seededRandom = Random(seedInt)

            val unlocked = if (initial || current.fmPads.isEmpty()) {
                Sub808KitGenerator.ALL_PADS
            } else {
                current.fmPads.filter { !it.isLocked }.map { it.index }.toSet()
            }
            val resolvedGenre = FmDrumSynth.resolveGenre(current.selectedFmGenre, Random(seedInt xor 0x404B00))
            val renderPads = emptySet<Int>()
            val rawGenerated = FmDrumSynth.generateRandomFmKit(resolvedGenre, current.rootNote, current.selectedScale, seededRandom, renderPads) { ensureActive() }
            val shapedGenerated = KitShaper.shapeKit(rawGenerated, current.dynamicsMode, current.tailLimitMode, seedInt, current.masterColorMode, unlocked) { ensureActive() }
            ensureActive()
            withContext(Dispatchers.Main.immediate) {

                val livePads = _state.value.fmPads
                val merged = mergeRolledPads(livePads, shapedGenerated, unlocked, initial)

                val (canPrev, canNext) = fmHistory.push(seedHex, resolvedGenre, merged, current.rootNote, current.selectedScale)
                _state.update {
                    it.copy(
                        resolvedFmGenre = resolvedGenre,
                        fmSeedHex = seedHex,
                        fmPads = merged,
                        canPrevFmKit = canPrev,
                        canNextFmKit = canNext,
                        statusMessage = if (it.activeTab == 2) "FM: ${resolvedGenre.shortLabel.uppercase()} #$seedHex (${Sub808Synth.noteName(current.rootNote)}) [${merged.count { p -> p.isLocked }} LCK]" else it.statusMessage
                    )
                }
            }
            persistAsync()
        }
    }

    fun rollModalKit(initial: Boolean = false) {
        modalRollJob?.cancel()
        modalRollJob = viewModelScope.launch(Dispatchers.Default) {
            val current = _state.value
            val seedInt = Random.nextInt(0x1000, 0x10000)
            val seedHex = "%04X".format(Locale.ROOT, seedInt)
            val seededRandom = Random(seedInt)

            val unlocked = if (initial || current.modalPads.isEmpty()) {
                Sub808KitGenerator.ALL_PADS
            } else {
                current.modalPads.filter { !it.isLocked }.map { it.index }.toSet()
            }
            val resolvedGenre = ModalDrumSynth.resolveGenre(current.selectedModalGenre, Random(seedInt xor 0x404B00))
            val renderPads = emptySet<Int>()
            val rawGenerated = ModalDrumSynth.generateRandomModalKit(resolvedGenre, current.rootNote, current.selectedScale, seededRandom, renderPads) { ensureActive() }
            val shapedGenerated = KitShaper.shapeKit(rawGenerated, current.dynamicsMode, current.tailLimitMode, seedInt, current.masterColorMode, unlocked) { ensureActive() }
            ensureActive()
            withContext(Dispatchers.Main.immediate) {

                val livePads = _state.value.modalPads
                val merged = mergeRolledPads(livePads, shapedGenerated, unlocked, initial)

                val (canPrev, canNext) = modalHistory.push(seedHex, resolvedGenre, merged, current.rootNote, current.selectedScale)
                _state.update {
                    it.copy(
                        resolvedModalGenre = resolvedGenre,
                        modalSeedHex = seedHex,
                        modalPads = merged,
                        canPrevModalKit = canPrev,
                        canNextModalKit = canNext,
                        statusMessage = if (it.activeTab == 3) "MDL: ${resolvedGenre.shortLabel.uppercase()} #$seedHex (${Sub808Synth.noteName(current.rootNote)}) [${merged.count { p -> p.isLocked }} LCK]" else it.statusMessage
                    )
                }
            }
            persistAsync()
        }
    }

    fun rollChipKit(initial: Boolean = false) {
        chipRollJob?.cancel()
        chipRollJob = viewModelScope.launch(Dispatchers.Default) {
            val current = _state.value
            val seedInt = Random.nextInt(0x1000, 0x10000)
            val seedHex = "%04X".format(Locale.ROOT, seedInt)
            val seededRandom = Random(seedInt)

            val unlocked = if (initial || current.chipPads.isEmpty()) {
                Sub808KitGenerator.ALL_PADS
            } else {
                current.chipPads.filter { !it.isLocked }.map { it.index }.toSet()
            }
            val resolvedGenre = ChipDrumSynth.resolveGenre(current.selectedChipGenre, Random(seedInt xor 0x404B00))
            val renderPads = emptySet<Int>()
            val rawGenerated = ChipDrumSynth.generateRandomChipKit(resolvedGenre, current.rootNote, current.selectedScale, seededRandom, renderPads) { ensureActive() }
            val shapedGenerated = KitShaper.shapeKit(rawGenerated, current.dynamicsMode, current.tailLimitMode, seedInt, current.masterColorMode, unlocked) { ensureActive() }
            ensureActive()
            withContext(Dispatchers.Main.immediate) {

                val livePads = _state.value.chipPads
                val merged = mergeRolledPads(livePads, shapedGenerated, unlocked, initial)

                val (canPrev, canNext) = chipHistory.push(seedHex, resolvedGenre, merged, current.rootNote, current.selectedScale)
                _state.update {
                    it.copy(
                        resolvedChipGenre = resolvedGenre,
                        chipSeedHex = seedHex,
                        chipPads = merged,
                        canPrevChipKit = canPrev,
                        canNextChipKit = canNext,
                        statusMessage = if (it.activeTab == 4) "CHP: ${resolvedGenre.shortLabel.uppercase()} #$seedHex (${Sub808Synth.noteName(current.rootNote)}) [${merged.count { p -> p.isLocked }} LCK]" else it.statusMessage
                    )
                }
            }
            persistAsync()
        }
    }

    fun rollAdditiveKit(initial: Boolean = false) {
        additiveRollJob?.cancel()
        additiveRollJob = viewModelScope.launch(Dispatchers.Default) {
            val current = _state.value
            val seedInt = Random.nextInt(0x1000, 0x10000)
            val seedHex = "%04X".format(Locale.ROOT, seedInt)
            val seededRandom = Random(seedInt)

            val unlocked = if (initial || current.additivePads.isEmpty()) {
                Sub808KitGenerator.ALL_PADS
            } else {
                current.additivePads.filter { !it.isLocked }.map { it.index }.toSet()
            }
            val resolvedGenre = AdditiveDrumSynth.resolveGenre(current.selectedAdditiveGenre, Random(seedInt xor 0x404B00))
            val renderPads = emptySet<Int>()
            val rawGenerated = AdditiveDrumSynth.generateRandomAdditiveKit(resolvedGenre, current.rootNote, current.selectedScale, seededRandom, renderPads) { ensureActive() }
            val shapedGenerated = KitShaper.shapeKit(rawGenerated, current.dynamicsMode, current.tailLimitMode, seedInt, current.masterColorMode, unlocked) { ensureActive() }
            ensureActive()
            withContext(Dispatchers.Main.immediate) {

                val livePads = _state.value.additivePads
                val merged = mergeRolledPads(livePads, shapedGenerated, unlocked, initial)

                val (canPrev, canNext) = additiveHistory.push(seedHex, resolvedGenre, merged, current.rootNote, current.selectedScale)
                _state.update {
                    it.copy(
                        resolvedAdditiveGenre = resolvedGenre,
                        additiveSeedHex = seedHex,
                        additivePads = merged,
                        canPrevAdditiveKit = canPrev,
                        canNextAdditiveKit = canNext,
                        statusMessage = if (it.activeTab == 5) "ADD: ${resolvedGenre.shortLabel.uppercase()} #$seedHex (${Sub808Synth.noteName(current.rootNote)}) [${merged.count { p -> p.isLocked }} LCK]" else it.statusMessage
                    )
                }
            }
            persistAsync()
        }
    }

    fun rollChordKit(initial: Boolean = false) {
        chordRollJob?.cancel()
        chordRollJob = viewModelScope.launch(Dispatchers.Default) {
            val current = _state.value
            val seedInt = Random.nextInt(0x1000, 0x10000)
            val seedHex = "%04X".format(Locale.ROOT, seedInt)
            val seededRandom = Random(seedInt)

            val unlocked = if (initial || current.chordPads.isEmpty()) {
                Sub808KitGenerator.ALL_PADS
            } else {
                current.chordPads.filter { !it.isLocked }.map { it.index }.toSet()
            }
            val resolvedGenre = ChordStabSynth.resolveGenre(current.selectedChordGenre, Random(seedInt xor 0x404B00))
            val renderPads = emptySet<Int>()
            val rawGenerated = ChordStabSynth.generateRandomChordKit(resolvedGenre, current.rootNote, current.selectedScale, seededRandom, renderPads) { ensureActive() }
            val shapedGenerated = KitShaper.shapeKit(rawGenerated, current.dynamicsMode, current.tailLimitMode, seedInt, current.masterColorMode, unlocked) { ensureActive() }
            ensureActive()
            withContext(Dispatchers.Main.immediate) {

                val livePads = _state.value.chordPads
                val merged = mergeRolledPads(livePads, shapedGenerated, unlocked, initial)

                val (canPrev, canNext) = chordHistory.push(seedHex, resolvedGenre, merged, current.rootNote, current.selectedScale)
                _state.update {
                    it.copy(
                        resolvedChordGenre = resolvedGenre,
                        chordSeedHex = seedHex,
                        chordPads = merged,
                        canPrevChordKit = canPrev,
                        canNextChordKit = canNext,
                        statusMessage = if (it.activeTab == 6) "CRD: ${resolvedGenre.shortLabel.uppercase()} #$seedHex (${Sub808Synth.noteName(current.rootNote)}) [${merged.count { p -> p.isLocked }} LCK]" else it.statusMessage
                    )
                }
            }
            persistAsync()
        }
    }

    fun rollPercKit(initial: Boolean = false) {
        percRollJob?.cancel()
        percRollJob = viewModelScope.launch(Dispatchers.Default) {
            val current = _state.value
            val seedInt = Random.nextInt(0x1000, 0x10000)
            val seedHex = "%04X".format(Locale.ROOT, seedInt)
            val seededRandom = Random(seedInt)

            val unlocked = if (initial || current.percPads.isEmpty()) {
                Sub808KitGenerator.ALL_PADS
            } else {
                current.percPads.filter { !it.isLocked }.map { it.index }.toSet()
            }
            val resolvedGenre = HandPercSynth.resolveGenre(current.selectedPercGenre, Random(seedInt xor 0x404B00))
            val renderPads = emptySet<Int>()
            val rawGenerated = HandPercSynth.generateRandomPercKit(resolvedGenre, current.rootNote, current.selectedScale, seededRandom, renderPads) { ensureActive() }
            val shapedGenerated = KitShaper.shapeKit(rawGenerated, current.dynamicsMode, current.tailLimitMode, seedInt, current.masterColorMode, unlocked) { ensureActive() }
            ensureActive()
            withContext(Dispatchers.Main.immediate) {

                val livePads = _state.value.percPads
                val merged = mergeRolledPads(livePads, shapedGenerated, unlocked, initial)

                val (canPrev, canNext) = percHistory.push(seedHex, resolvedGenre, merged, current.rootNote, current.selectedScale)
                _state.update {
                    it.copy(
                        resolvedPercGenre = resolvedGenre,
                        percSeedHex = seedHex,
                        percPads = merged,
                        canPrevPercKit = canPrev,
                        canNextPercKit = canNext,
                        statusMessage = if (it.activeTab == 7) "LAT: ${resolvedGenre.shortLabel.uppercase()} #$seedHex (${Sub808Synth.noteName(current.rootNote)}) [${merged.count { p -> p.isLocked }} LCK]" else it.statusMessage
                    )
                }
            }
            persistAsync()
        }
    }

    fun rollSfxKit(initial: Boolean = false) {
        sfxRollJob?.cancel()
        sfxRollJob = viewModelScope.launch(Dispatchers.Default) {
            val current = _state.value
            val seedInt = Random.nextInt(0x1000, 0x10000)
            val seedHex = "%04X".format(Locale.ROOT, seedInt)
            val seededRandom = Random(seedInt)

            val unlocked = if (initial || current.sfxPads.isEmpty()) {
                Sub808KitGenerator.ALL_PADS
            } else {
                current.sfxPads.filter { !it.isLocked }.map { it.index }.toSet()
            }
            val resolvedGenre = DubSirenSynth.resolveGenre(current.selectedSfxGenre, Random(seedInt xor 0x404B00))
            val rawGenerated = DubSirenSynth.generateRandomSfxKit(resolvedGenre, current.rootNote, current.selectedScale, seededRandom, emptySet()) { ensureActive() }
            val shapedGenerated = KitShaper.shapeKit(rawGenerated, current.dynamicsMode, current.tailLimitMode, seedInt, current.masterColorMode, unlocked) { ensureActive() }
            ensureActive()
            withContext(Dispatchers.Main.immediate) {

                val livePads = _state.value.sfxPads
                val merged = mergeRolledPads(livePads, shapedGenerated, unlocked, initial)

                val (canPrev, canNext) = sfxHistory.push(seedHex, resolvedGenre, merged, current.rootNote, current.selectedScale)
                _state.update {
                    it.copy(
                        resolvedSfxGenre = resolvedGenre,
                        sfxSeedHex = seedHex,
                        sfxPads = merged,
                        canPrevSfxKit = canPrev,
                        canNextSfxKit = canNext,
                        statusMessage = if (it.activeTab == 9) "SFX: ${resolvedGenre.shortLabel.uppercase()} #$seedHex (${Sub808Synth.noteName(current.rootNote)}) [${merged.count { p -> p.isLocked }} LCK]" else it.statusMessage
                    )
                }
            }
            persistAsync()
        }
    }

    fun rollBentKit(initial: Boolean = false) {
        bentRollJob?.cancel()
        bentRollJob = viewModelScope.launch(Dispatchers.Default) {
            val current = _state.value
            val seedInt = Random.nextInt(0x1000, 0x10000)
            val seedHex = "%04X".format(Locale.ROOT, seedInt)
            val seededRandom = Random(seedInt)

            val unlocked = if (initial || current.bentPads.isEmpty()) {
                Sub808KitGenerator.ALL_PADS
            } else {
                current.bentPads.filter { !it.isLocked }.map { it.index }.toSet()
            }
            val resolvedGenre = CircuitBentSynth.resolveGenre(current.selectedBentGenre, Random(seedInt xor 0x404B00))
            val rawGenerated = CircuitBentSynth.generateRandomBentKit(resolvedGenre, current.rootNote, current.selectedScale, seededRandom, emptySet()) { ensureActive() }
            val shapedGenerated = KitShaper.shapeKit(rawGenerated, current.dynamicsMode, current.tailLimitMode, seedInt, current.masterColorMode, unlocked) { ensureActive() }
            ensureActive()
            withContext(Dispatchers.Main.immediate) {

                val livePads = _state.value.bentPads
                val merged = mergeRolledPads(livePads, shapedGenerated, unlocked, initial)

                val (canPrev, canNext) = bentHistory.push(seedHex, resolvedGenre, merged, current.rootNote, current.selectedScale)
                _state.update {
                    it.copy(
                        resolvedBentGenre = resolvedGenre,
                        bentSeedHex = seedHex,
                        bentPads = merged,
                        canPrevBentKit = canPrev,
                        canNextBentKit = canNext,
                        statusMessage = if (it.activeTab == 10) "BNT: ${resolvedGenre.shortLabel.uppercase()} #$seedHex (${Sub808Synth.noteName(current.rootNote)}) [${merged.count { p -> p.isLocked }} LCK]" else it.statusMessage
                    )
                }
            }
            persistAsync()
        }
    }

    fun rollHybridKit(initial: Boolean = false) {
        hybridRollJob?.cancel()
        hybridRollJob = viewModelScope.launch(Dispatchers.Default) {
            val current = _state.value
            val seedInt = Random.nextInt(0x1000, 0x10000)
            val seedHex = "%04X".format(Locale.ROOT, seedInt)
            val seededRandom = Random(seedInt)

            val unlocked = if (initial || current.hybridPads.isEmpty()) {
                Sub808KitGenerator.ALL_PADS
            } else {
                current.hybridPads.filter { !it.isLocked }.map { it.index }.toSet()
            }
            val resolvedGenre = HybridKitGenerator.resolveGenre(current.selectedHybridGenre, Random(seedInt xor 0x404B00))
            val renderPads = emptySet<Int>()
            val rawGenerated = HybridKitGenerator.generateRandomHybridKit(resolvedGenre, current.rootNote, current.selectedScale, seededRandom, renderPads) { ensureActive() }
            val shapedGenerated = KitShaper.shapeKit(rawGenerated, current.dynamicsMode, current.tailLimitMode, seedInt, current.masterColorMode, unlocked) { ensureActive() }
            ensureActive()
            withContext(Dispatchers.Main.immediate) {

                val livePads = _state.value.hybridPads
                val merged = mergeRolledPads(livePads, shapedGenerated, unlocked, initial)

                val (canPrev, canNext) = hybridHistory.push(seedHex, resolvedGenre, merged, current.rootNote, current.selectedScale)
                _state.update {
                    it.copy(
                        resolvedHybridGenre = resolvedGenre,
                        hybridSeedHex = seedHex,
                        hybridPads = merged,
                        canPrevHybridKit = canPrev,
                        canNextHybridKit = canNext,
                        statusMessage = if (it.activeTab == 11) "HYB: ${resolvedGenre.shortLabel.uppercase()} #$seedHex (${Sub808Synth.noteName(current.rootNote)}) [${merged.count { p -> p.isLocked }} LCK]" else it.statusMessage
                    )
                }
            }
            persistAsync()
        }
    }

    fun rollMembraneKit(initial: Boolean = false) {
        membraneRollJob?.cancel()
        membraneRollJob = viewModelScope.launch(Dispatchers.Default) {
            val current = _state.value
            val seedInt = Random.nextInt(0x1000, 0x10000)
            val seedHex = "%04X".format(Locale.ROOT, seedInt)
            val seededRandom = Random(seedInt)

            val unlocked = if (initial || current.membranePads.isEmpty()) {
                Sub808KitGenerator.ALL_PADS
            } else {
                current.membranePads.filter { !it.isLocked }.map { it.index }.toSet()
            }
            val resolvedGenre = MembraneDrumSynth.resolveGenre(current.selectedMembraneGenre, Random(seedInt xor 0x404B00))
            val rawGenerated = MembraneDrumSynth.generateRandomMembraneKit(resolvedGenre, current.rootNote, current.selectedScale, seededRandom, emptySet()) { ensureActive() }
            val shapedGenerated = KitShaper.shapeKit(rawGenerated, current.dynamicsMode, current.tailLimitMode, seedInt, current.masterColorMode, unlocked) { ensureActive() }
            ensureActive()
            withContext(Dispatchers.Main.immediate) {

                val livePads = _state.value.membranePads
                val merged = mergeRolledPads(livePads, shapedGenerated, unlocked, initial)

                val (canPrev, canNext) = membraneHistory.push(seedHex, resolvedGenre, merged, current.rootNote, current.selectedScale)
                _state.update {
                    it.copy(
                        resolvedMembraneGenre = resolvedGenre,
                        membraneSeedHex = seedHex,
                        membranePads = merged,
                        canPrevMembraneKit = canPrev,
                        canNextMembraneKit = canNext,
                        statusMessage = if (it.activeTab == 12) "PRC: ${resolvedGenre.shortLabel.uppercase()} #$seedHex (${Sub808Synth.noteName(current.rootNote)}) [${merged.count { p -> p.isLocked }} LCK]" else it.statusMessage
                    )
                }
            }
            persistAsync()
        }
    }

    fun rollBrassKit(initial: Boolean = false) {
        brassRollJob?.cancel()
        brassRollJob = viewModelScope.launch(Dispatchers.Default) {
            val current = _state.value
            val seedInt = Random.nextInt(0x1000, 0x10000)
            val seedHex = "%04X".format(Locale.ROOT, seedInt)
            val seededRandom = Random(seedInt)

            val unlocked = if (initial || current.brassPads.isEmpty()) {
                Sub808KitGenerator.ALL_PADS
            } else {
                current.brassPads.filter { !it.isLocked }.map { it.index }.toSet()
            }
            val resolvedGenre = BrassHornSynth.resolveGenre(current.selectedBrassGenre, Random(seedInt xor 0x404B00))
            val rawGenerated = BrassHornSynth.generateRandomBrassKit(resolvedGenre, current.rootNote, current.selectedScale, seededRandom, emptySet()) { ensureActive() }
            val shapedGenerated = KitShaper.shapeKit(rawGenerated, current.dynamicsMode, current.tailLimitMode, seedInt, current.masterColorMode, unlocked) { ensureActive() }
            ensureActive()
            withContext(Dispatchers.Main.immediate) {

                val livePads = _state.value.brassPads
                val merged = mergeRolledPads(livePads, shapedGenerated, unlocked, initial)

                val (canPrev, canNext) = brassHistory.push(seedHex, resolvedGenre, merged, current.rootNote, current.selectedScale)
                _state.update {
                    it.copy(
                        resolvedBrassGenre = resolvedGenre,
                        brassSeedHex = seedHex,
                        brassPads = merged,
                        canPrevBrassKit = canPrev,
                        canNextBrassKit = canNext,
                        statusMessage = if (it.activeTab == 13) "BRS: ${resolvedGenre.shortLabel.uppercase()} #$seedHex (${Sub808Synth.noteName(current.rootNote)}) [${merged.count { p -> p.isLocked }} LCK]" else it.statusMessage
                    )
                }
            }
            persistAsync()
        }
    }

    fun rollPluckKit(initial: Boolean = false) {
        pluckRollJob?.cancel()
        pluckRollJob = viewModelScope.launch(Dispatchers.Default) {
            val current = _state.value
            val seedInt = Random.nextInt(0x1000, 0x10000)
            val seedHex = "%04X".format(Locale.ROOT, seedInt)
            val seededRandom = Random(seedInt)

            val unlocked = if (initial || current.pluckPads.isEmpty()) {
                Sub808KitGenerator.ALL_PADS
            } else {
                current.pluckPads.filter { !it.isLocked }.map { it.index }.toSet()
            }
            val resolvedGenre = SuperPluckSynth.resolveGenre(current.selectedPluckGenre, Random(seedInt xor 0x404B00))
            val rawGenerated = SuperPluckSynth.generateRandomPluckKit(resolvedGenre, current.rootNote, current.selectedScale, seededRandom, emptySet()) { ensureActive() }
            val shapedGenerated = KitShaper.shapeKit(rawGenerated, current.dynamicsMode, current.tailLimitMode, seedInt, current.masterColorMode, unlocked) { ensureActive() }
            ensureActive()
            withContext(Dispatchers.Main.immediate) {

                val livePads = _state.value.pluckPads
                val merged = mergeRolledPads(livePads, shapedGenerated, unlocked, initial)

                val (canPrev, canNext) = pluckHistory.push(seedHex, resolvedGenre, merged, current.rootNote, current.selectedScale)
                _state.update {
                    it.copy(
                        resolvedPluckGenre = resolvedGenre,
                        pluckSeedHex = seedHex,
                        pluckPads = merged,
                        canPrevPluckKit = canPrev,
                        canNextPluckKit = canNext,
                        statusMessage = if (it.activeTab == 15) "PLK: ${resolvedGenre.shortLabel.uppercase()} #$seedHex (${Sub808Synth.noteName(current.rootNote)}) [${merged.count { p -> p.isLocked }} LCK]" else it.statusMessage
                    )
                }
            }
            persistAsync()
        }
    }

    fun rollClubStabKit(initial: Boolean = false) {
        clubStabRollJob?.cancel()
        clubStabRollJob = viewModelScope.launch(Dispatchers.Default) {
            val current = _state.value
            val seedInt = Random.nextInt(0x1000, 0x10000)
            val seedHex = "%04X".format(Locale.ROOT, seedInt)
            val seededRandom = Random(seedInt)

            val unlocked = if (initial || current.clubStabPads.isEmpty()) {
                Sub808KitGenerator.ALL_PADS
            } else {
                current.clubStabPads.filter { !it.isLocked }.map { it.index }.toSet()
            }
            val resolvedGenre = ClubStabSynth.resolveGenre(current.selectedClubStabGenre, Random(seedInt xor 0x404B00))
            val rawGenerated = ClubStabSynth.generateRandomClubStabKit(resolvedGenre, current.rootNote, current.selectedScale, seededRandom, emptySet()) { ensureActive() }
            val shapedGenerated = KitShaper.shapeKit(rawGenerated, current.dynamicsMode, current.tailLimitMode, seedInt, current.masterColorMode, unlocked) { ensureActive() }
            ensureActive()
            withContext(Dispatchers.Main.immediate) {

                val livePads = _state.value.clubStabPads
                val merged = mergeRolledPads(livePads, shapedGenerated, unlocked, initial)

                val (canPrev, canNext) = clubStabHistory.push(seedHex, resolvedGenre, merged, current.rootNote, current.selectedScale)
                _state.update {
                    it.copy(
                        resolvedClubStabGenre = resolvedGenre,
                        clubStabSeedHex = seedHex,
                        clubStabPads = merged,
                        canPrevClubStabKit = canPrev,
                        canNextClubStabKit = canNext,
                        statusMessage = if (it.activeTab == 16) "STB: ${resolvedGenre.shortLabel.uppercase()} #$seedHex (${Sub808Synth.noteName(current.rootNote)}) [${merged.count { p -> p.isLocked }} LCK]" else it.statusMessage
                    )
                }
            }
            persistAsync()
        }
    }

    fun rollAfricanPercKit(initial: Boolean = false) {
        africanPercRollJob?.cancel()
        africanPercRollJob = viewModelScope.launch(Dispatchers.Default) {
            val current = _state.value
            val seedInt = Random.nextInt(0x1000, 0x10000)
            val seedHex = "%04X".format(Locale.ROOT, seedInt)
            val seededRandom = Random(seedInt)

            val unlocked = if (initial || current.africanPercPads.isEmpty()) {
                Sub808KitGenerator.ALL_PADS
            } else {
                current.africanPercPads.filter { !it.isLocked }.map { it.index }.toSet()
            }
            val resolvedGenre = AfricanPercSynth.resolveGenre(current.selectedAfricanPercGenre, Random(seedInt xor 0x404B00))
            val rawGenerated = AfricanPercSynth.generateRandomAfricanPercKit(resolvedGenre, current.rootNote, current.selectedScale, seededRandom, emptySet()) { ensureActive() }
            val shapedGenerated = KitShaper.shapeKit(rawGenerated, current.dynamicsMode, current.tailLimitMode, seedInt, current.masterColorMode, unlocked) { ensureActive() }
            ensureActive()
            withContext(Dispatchers.Main.immediate) {

                val livePads = _state.value.africanPercPads
                val merged = mergeRolledPads(livePads, shapedGenerated, unlocked, initial)

                val (canPrev, canNext) = africanPercHistory.push(seedHex, resolvedGenre, merged, current.rootNote, current.selectedScale)
                _state.update {
                    it.copy(
                        resolvedAfricanPercGenre = resolvedGenre,
                        africanPercSeedHex = seedHex,
                        africanPercPads = merged,
                        canPrevAfricanPercKit = canPrev,
                        canNextAfricanPercKit = canNext,
                        statusMessage = if (it.activeTab == 17) "AFR: ${resolvedGenre.shortLabel.uppercase()} #$seedHex (${Sub808Synth.noteName(current.rootNote)}) [${merged.count { p -> p.isLocked }} LCK]" else it.statusMessage
                    )
                }
            }
            persistAsync()
        }
    }

    fun rollAsianPercKit(initial: Boolean = false) {
        asianPercRollJob?.cancel()
        asianPercRollJob = viewModelScope.launch(Dispatchers.Default) {
            val current = _state.value
            val seedInt = Random.nextInt(0x1000, 0x10000)
            val seedHex = "%04X".format(Locale.ROOT, seedInt)
            val seededRandom = Random(seedInt)

            val unlocked = if (initial || current.asianPercPads.isEmpty()) {
                Sub808KitGenerator.ALL_PADS
            } else {
                current.asianPercPads.filter { !it.isLocked }.map { it.index }.toSet()
            }
            val resolvedGenre = AsianPercSynth.resolveGenre(current.selectedAsianPercGenre, Random(seedInt xor 0x404B00))
            val rawGenerated = AsianPercSynth.generateRandomAsianPercKit(resolvedGenre, current.rootNote, current.selectedScale, seededRandom, emptySet()) { ensureActive() }
            val shapedGenerated = KitShaper.shapeKit(rawGenerated, current.dynamicsMode, current.tailLimitMode, seedInt, current.masterColorMode, unlocked) { ensureActive() }
            ensureActive()
            withContext(Dispatchers.Main.immediate) {

                val livePads = _state.value.asianPercPads
                val merged = mergeRolledPads(livePads, shapedGenerated, unlocked, initial)

                val (canPrev, canNext) = asianPercHistory.push(seedHex, resolvedGenre, merged, current.rootNote, current.selectedScale)
                _state.update {
                    it.copy(
                        resolvedAsianPercGenre = resolvedGenre,
                        asianPercSeedHex = seedHex,
                        asianPercPads = merged,
                        canPrevAsianPercKit = canPrev,
                        canNextAsianPercKit = canNext,
                        statusMessage = if (it.activeTab == 18) "ASI: ${resolvedGenre.shortLabel.uppercase()} #$seedHex (${Sub808Synth.noteName(current.rootNote)}) [${merged.count { p -> p.isLocked }} LCK]" else it.statusMessage
                    )
                }
            }
            persistAsync()
        }
    }

    fun stepPrevKit() {
        val tab = _state.value.activeTab.takeIf { it in 0..18 } ?: lastKitTab
        when (tab) {
            1 -> sub808History.stepPrev()?.let { (e, prev, next) ->
                _state.update { it.copy(rootNote = e.rootNote, selectedScale = e.scale, resolved808Genre = e.genre, sub808SeedHex = e.seedHex, sub808Pads = e.pads, canPrev808Kit = prev, canNext808Kit = next, statusMessage = "PREV 808: ${e.genre.shortLabel.uppercase()} #${e.seedHex}") }
            }
            2 -> fmHistory.stepPrev()?.let { (e, prev, next) ->
                _state.update { it.copy(rootNote = e.rootNote, selectedScale = e.scale, resolvedFmGenre = e.genre, fmSeedHex = e.seedHex, fmPads = e.pads, canPrevFmKit = prev, canNextFmKit = next, statusMessage = "PREV FM: ${e.genre.shortLabel.uppercase()} #${e.seedHex}") }
            }
            3 -> modalHistory.stepPrev()?.let { (e, prev, next) ->
                _state.update { it.copy(rootNote = e.rootNote, selectedScale = e.scale, resolvedModalGenre = e.genre, modalSeedHex = e.seedHex, modalPads = e.pads, canPrevModalKit = prev, canNextModalKit = next, statusMessage = "PREV MDL: ${e.genre.shortLabel.uppercase()} #${e.seedHex}") }
            }
            4 -> chipHistory.stepPrev()?.let { (e, prev, next) ->
                _state.update { it.copy(rootNote = e.rootNote, selectedScale = e.scale, resolvedChipGenre = e.genre, chipSeedHex = e.seedHex, chipPads = e.pads, canPrevChipKit = prev, canNextChipKit = next, statusMessage = "PREV CHP: ${e.genre.shortLabel.uppercase()} #${e.seedHex}") }
            }
            5 -> additiveHistory.stepPrev()?.let { (e, prev, next) ->
                _state.update { it.copy(rootNote = e.rootNote, selectedScale = e.scale, resolvedAdditiveGenre = e.genre, additiveSeedHex = e.seedHex, additivePads = e.pads, canPrevAdditiveKit = prev, canNextAdditiveKit = next, statusMessage = "PREV ADD: ${e.genre.shortLabel.uppercase()} #${e.seedHex}") }
            }
            6 -> chordHistory.stepPrev()?.let { (e, prev, next) ->
                _state.update { it.copy(rootNote = e.rootNote, selectedScale = e.scale, resolvedChordGenre = e.genre, chordSeedHex = e.seedHex, chordPads = e.pads, canPrevChordKit = prev, canNextChordKit = next, statusMessage = "PREV CRD: ${e.genre.shortLabel.uppercase()} #${e.seedHex}") }
            }
            7 -> percHistory.stepPrev()?.let { (e, prev, next) ->
                _state.update { it.copy(rootNote = e.rootNote, selectedScale = e.scale, resolvedPercGenre = e.genre, percSeedHex = e.seedHex, percPads = e.pads, canPrevPercKit = prev, canNextPercKit = next, statusMessage = "PREV LAT: ${e.genre.shortLabel.uppercase()} #${e.seedHex}") }
            }
            9 -> sfxHistory.stepPrev()?.let { (e, prev, next) ->
                _state.update { it.copy(rootNote = e.rootNote, selectedScale = e.scale, resolvedSfxGenre = e.genre, sfxSeedHex = e.seedHex, sfxPads = e.pads, canPrevSfxKit = prev, canNextSfxKit = next, statusMessage = "PREV SFX: ${e.genre.shortLabel.uppercase()} #${e.seedHex}") }
            }
            10 -> bentHistory.stepPrev()?.let { (e, prev, next) ->
                _state.update { it.copy(rootNote = e.rootNote, selectedScale = e.scale, resolvedBentGenre = e.genre, bentSeedHex = e.seedHex, bentPads = e.pads, canPrevBentKit = prev, canNextBentKit = next, statusMessage = "PREV BNT: ${e.genre.shortLabel.uppercase()} #${e.seedHex}") }
            }
            11 -> hybridHistory.stepPrev()?.let { (e, prev, next) ->
                _state.update { it.copy(rootNote = e.rootNote, selectedScale = e.scale, resolvedHybridGenre = e.genre, hybridSeedHex = e.seedHex, hybridPads = e.pads, canPrevHybridKit = prev, canNextHybridKit = next, statusMessage = "PREV HYB: ${e.genre.shortLabel.uppercase()} #${e.seedHex}") }
            }
            12 -> membraneHistory.stepPrev()?.let { (e, prev, next) ->
                _state.update { it.copy(rootNote = e.rootNote, selectedScale = e.scale, resolvedMembraneGenre = e.genre, membraneSeedHex = e.seedHex, membranePads = e.pads, canPrevMembraneKit = prev, canNextMembraneKit = next, statusMessage = "PREV PRC: ${e.genre.shortLabel.uppercase()} #${e.seedHex}") }
            }
            13 -> brassHistory.stepPrev()?.let { (e, prev, next) ->
                _state.update { it.copy(rootNote = e.rootNote, selectedScale = e.scale, resolvedBrassGenre = e.genre, brassSeedHex = e.seedHex, brassPads = e.pads, canPrevBrassKit = prev, canNextBrassKit = next, statusMessage = "PREV BRS: ${e.genre.shortLabel.uppercase()} #${e.seedHex}") }
            }
            15 -> pluckHistory.stepPrev()?.let { (e, prev, next) ->
                _state.update { it.copy(rootNote = e.rootNote, selectedScale = e.scale, resolvedPluckGenre = e.genre, pluckSeedHex = e.seedHex, pluckPads = e.pads, canPrevPluckKit = prev, canNextPluckKit = next, statusMessage = "PREV PLK: ${e.genre.shortLabel.uppercase()} #${e.seedHex}") }
            }
            16 -> clubStabHistory.stepPrev()?.let { (e, prev, next) ->
                _state.update { it.copy(rootNote = e.rootNote, selectedScale = e.scale, resolvedClubStabGenre = e.genre, clubStabSeedHex = e.seedHex, clubStabPads = e.pads, canPrevClubStabKit = prev, canNextClubStabKit = next, statusMessage = "PREV STB: ${e.genre.shortLabel.uppercase()} #${e.seedHex}") }
            }
            17 -> africanPercHistory.stepPrev()?.let { (e, prev, next) ->
                _state.update { it.copy(rootNote = e.rootNote, selectedScale = e.scale, resolvedAfricanPercGenre = e.genre, africanPercSeedHex = e.seedHex, africanPercPads = e.pads, canPrevAfricanPercKit = prev, canNextAfricanPercKit = next, statusMessage = "PREV AFR: ${e.genre.shortLabel.uppercase()} #${e.seedHex}") }
            }
            18 -> asianPercHistory.stepPrev()?.let { (e, prev, next) ->
                _state.update { it.copy(rootNote = e.rootNote, selectedScale = e.scale, resolvedAsianPercGenre = e.genre, asianPercSeedHex = e.seedHex, asianPercPads = e.pads, canPrevAsianPercKit = prev, canNextAsianPercKit = next, statusMessage = "PREV ASI: ${e.genre.shortLabel.uppercase()} #${e.seedHex}") }
            }
            else -> drumHistory.stepPrev()?.let { (e, prev, next) ->
                _state.update { it.copy(rootNote = e.rootNote, selectedScale = e.scale, resolvedDrumGenre = e.genre, drumSeedHex = e.seedHex, drumPads = e.pads, canPrevDrumKit = prev, canNextDrumKit = next, statusMessage = "PREV VA: ${e.genre.shortLabel.uppercase()} #${e.seedHex}") }
            }
        }
        persistAsync()
    }

    fun stepNextKit() {
        val tab = _state.value.activeTab.takeIf { it in 0..18 } ?: lastKitTab
        when (tab) {
            1 -> sub808History.stepNext()?.let { (e, prev, next) ->
                _state.update { it.copy(rootNote = e.rootNote, selectedScale = e.scale, resolved808Genre = e.genre, sub808SeedHex = e.seedHex, sub808Pads = e.pads, canPrev808Kit = prev, canNext808Kit = next, statusMessage = "NEXT 808: ${e.genre.shortLabel.uppercase()} #${e.seedHex}") }
            }
            2 -> fmHistory.stepNext()?.let { (e, prev, next) ->
                _state.update { it.copy(rootNote = e.rootNote, selectedScale = e.scale, resolvedFmGenre = e.genre, fmSeedHex = e.seedHex, fmPads = e.pads, canPrevFmKit = prev, canNextFmKit = next, statusMessage = "NEXT FM: ${e.genre.shortLabel.uppercase()} #${e.seedHex}") }
            }
            3 -> modalHistory.stepNext()?.let { (e, prev, next) ->
                _state.update { it.copy(rootNote = e.rootNote, selectedScale = e.scale, resolvedModalGenre = e.genre, modalSeedHex = e.seedHex, modalPads = e.pads, canPrevModalKit = prev, canNextModalKit = next, statusMessage = "NEXT MDL: ${e.genre.shortLabel.uppercase()} #${e.seedHex}") }
            }
            4 -> chipHistory.stepNext()?.let { (e, prev, next) ->
                _state.update { it.copy(rootNote = e.rootNote, selectedScale = e.scale, resolvedChipGenre = e.genre, chipSeedHex = e.seedHex, chipPads = e.pads, canPrevChipKit = prev, canNextChipKit = next, statusMessage = "NEXT CHP: ${e.genre.shortLabel.uppercase()} #${e.seedHex}") }
            }
            5 -> additiveHistory.stepNext()?.let { (e, prev, next) ->
                _state.update { it.copy(rootNote = e.rootNote, selectedScale = e.scale, resolvedAdditiveGenre = e.genre, additiveSeedHex = e.seedHex, additivePads = e.pads, canPrevAdditiveKit = prev, canNextAdditiveKit = next, statusMessage = "NEXT ADD: ${e.genre.shortLabel.uppercase()} #${e.seedHex}") }
            }
            6 -> chordHistory.stepNext()?.let { (e, prev, next) ->
                _state.update { it.copy(rootNote = e.rootNote, selectedScale = e.scale, resolvedChordGenre = e.genre, chordSeedHex = e.seedHex, chordPads = e.pads, canPrevChordKit = prev, canNextChordKit = next, statusMessage = "NEXT CRD: ${e.genre.shortLabel.uppercase()} #${e.seedHex}") }
            }
            7 -> percHistory.stepNext()?.let { (e, prev, next) ->
                _state.update { it.copy(rootNote = e.rootNote, selectedScale = e.scale, resolvedPercGenre = e.genre, percSeedHex = e.seedHex, percPads = e.pads, canPrevPercKit = prev, canNextPercKit = next, statusMessage = "NEXT LAT: ${e.genre.shortLabel.uppercase()} #${e.seedHex}") }
            }
            9 -> sfxHistory.stepNext()?.let { (e, prev, next) ->
                _state.update { it.copy(rootNote = e.rootNote, selectedScale = e.scale, resolvedSfxGenre = e.genre, sfxSeedHex = e.seedHex, sfxPads = e.pads, canPrevSfxKit = prev, canNextSfxKit = next, statusMessage = "NEXT SFX: ${e.genre.shortLabel.uppercase()} #${e.seedHex}") }
            }
            10 -> bentHistory.stepNext()?.let { (e, prev, next) ->
                _state.update { it.copy(rootNote = e.rootNote, selectedScale = e.scale, resolvedBentGenre = e.genre, bentSeedHex = e.seedHex, bentPads = e.pads, canPrevBentKit = prev, canNextBentKit = next, statusMessage = "NEXT BNT: ${e.genre.shortLabel.uppercase()} #${e.seedHex}") }
            }
            11 -> hybridHistory.stepNext()?.let { (e, prev, next) ->
                _state.update { it.copy(rootNote = e.rootNote, selectedScale = e.scale, resolvedHybridGenre = e.genre, hybridSeedHex = e.seedHex, hybridPads = e.pads, canPrevHybridKit = prev, canNextHybridKit = next, statusMessage = "NEXT HYB: ${e.genre.shortLabel.uppercase()} #${e.seedHex}") }
            }
            12 -> membraneHistory.stepNext()?.let { (e, prev, next) ->
                _state.update { it.copy(rootNote = e.rootNote, selectedScale = e.scale, resolvedMembraneGenre = e.genre, membraneSeedHex = e.seedHex, membranePads = e.pads, canPrevMembraneKit = prev, canNextMembraneKit = next, statusMessage = "NEXT PRC: ${e.genre.shortLabel.uppercase()} #${e.seedHex}") }
            }
            13 -> brassHistory.stepNext()?.let { (e, prev, next) ->
                _state.update { it.copy(rootNote = e.rootNote, selectedScale = e.scale, resolvedBrassGenre = e.genre, brassSeedHex = e.seedHex, brassPads = e.pads, canPrevBrassKit = prev, canNextBrassKit = next, statusMessage = "NEXT BRS: ${e.genre.shortLabel.uppercase()} #${e.seedHex}") }
            }
            15 -> pluckHistory.stepNext()?.let { (e, prev, next) ->
                _state.update { it.copy(rootNote = e.rootNote, selectedScale = e.scale, resolvedPluckGenre = e.genre, pluckSeedHex = e.seedHex, pluckPads = e.pads, canPrevPluckKit = prev, canNextPluckKit = next, statusMessage = "NEXT PLK: ${e.genre.shortLabel.uppercase()} #${e.seedHex}") }
            }
            16 -> clubStabHistory.stepNext()?.let { (e, prev, next) ->
                _state.update { it.copy(rootNote = e.rootNote, selectedScale = e.scale, resolvedClubStabGenre = e.genre, clubStabSeedHex = e.seedHex, clubStabPads = e.pads, canPrevClubStabKit = prev, canNextClubStabKit = next, statusMessage = "NEXT STB: ${e.genre.shortLabel.uppercase()} #${e.seedHex}") }
            }
            17 -> africanPercHistory.stepNext()?.let { (e, prev, next) ->
                _state.update { it.copy(rootNote = e.rootNote, selectedScale = e.scale, resolvedAfricanPercGenre = e.genre, africanPercSeedHex = e.seedHex, africanPercPads = e.pads, canPrevAfricanPercKit = prev, canNextAfricanPercKit = next, statusMessage = "NEXT AFR: ${e.genre.shortLabel.uppercase()} #${e.seedHex}") }
            }
            18 -> asianPercHistory.stepNext()?.let { (e, prev, next) ->
                _state.update { it.copy(rootNote = e.rootNote, selectedScale = e.scale, resolvedAsianPercGenre = e.genre, asianPercSeedHex = e.seedHex, asianPercPads = e.pads, canPrevAsianPercKit = prev, canNextAsianPercKit = next, statusMessage = "NEXT ASI: ${e.genre.shortLabel.uppercase()} #${e.seedHex}") }
            }
            else -> drumHistory.stepNext()?.let { (e, prev, next) ->
                _state.update { it.copy(rootNote = e.rootNote, selectedScale = e.scale, resolvedDrumGenre = e.genre, drumSeedHex = e.seedHex, drumPads = e.pads, canPrevDrumKit = prev, canNextDrumKit = next, statusMessage = "NEXT VA: ${e.genre.shortLabel.uppercase()} #${e.seedHex}") }
            }
        }
        persistAsync()
    }

    fun previewActivePad(padIndex: Int, fromSequencer: Boolean = false) {
        val current = _state.value
        val slot = current.activePads.getOrNull(padIndex) ?: return
        if (slot.isEmptyCollectorSlot()) {
            if (!fromSequencer) {
                _state.update {
                    it.copy(
                        selectedPadIndex = padIndex,
                        statusMessage = if (it.isExporting) it.statusMessage else "[PADS] B${current.activeCollectorBankIndex + 1} PAD %02d EMPTY".format(Locale.ROOT, padIndex + 1)
                    )
                }
            }
            return
        }
        if (!fromSequencer) previewPlayer.playPad(slot.kitPad, current.activeTab * 16 + padIndex, allowLive = current.masterColorMode == MasterColorMode.CLEAN)

        current.midiLiveTarget.bankIndex?.let { bankIdx ->
            midiTrigger.triggerPad(padIndex = padIndex, bankIndex = bankIdx)
        }

        flashPad(padIndex, fromSequencer, slot.kitPad.name)
    }

    private fun flashPad(padIndex: Int, fromSequencer: Boolean, padName: String = "") {
        padFlashJobs[padIndex]?.cancel()
        padFlashJobs[padIndex] = viewModelScope.launch {
            _state.update {
                it.copy(
                    selectedPadIndex = if (fromSequencer) it.selectedPadIndex else padIndex,
                    activePadIndices = it.activePadIndices + padIndex,
                    statusMessage = if (it.isExporting || fromSequencer) it.statusMessage else "TRIG %02d: %s".format(Locale.ROOT, padIndex + 1, padName.uppercase())
                )
            }
            delay(115)
            _state.update { st ->
                st.copy(activePadIndices = st.activePadIndices - padIndex)
            }
        }
    }

    fun cyclePreviewArticulation() {
        val pad = _state.value.activePads.getOrNull(_state.value.selectedPadIndex)?.kitPad ?: return
        pad.percPatch?.let { perc ->
            val arts = HandPercArticulation.entries
            val nextArt = arts[(arts.indexOf(perc.articulation).coerceAtLeast(0) + 1) % arts.size]
            tweakSelectedPad(handPercArticulation = nextArt)
            return
        }
        val options = pad.voice?.articulations() ?: return
        tweakSelectedPad(articulation = options[(options.indexOf(pad.articulation).coerceAtLeast(0) + 1) % options.size])
    }

    fun togglePadTweak() {
        _state.update { it.copy(showPadTweak = !it.showPadTweak) }
    }

    fun tweakSelectedPad(
        pitchDeltaSemis: Float = 0f,
        decayMult: Float = 1f,
        toneMult: Float = 1f,
        driveDelta: Float = 0f,
        punchDelta: Float = 0f,
        resDelta: Float = 0f,
        articulation: VoiceArticulation? = null,
        handPercArticulation: HandPercArticulation? = null
    ) {
        val snap = _state.value
        if (!isPadGridTab(snap.activeTab)) return
        val tab = snap.activeTab
        val collectorBankIdx = if (tab == 20) snap.activeCollectorBankIndex else -1
        val padIdx = snap.selectedPadIndex.coerceIn(0, 15)
        val slot = snap.activePads.getOrNull(padIdx) ?: return
        if (slot.isEmptyCollectorSlot()) return

        tweakJob?.cancel()
        tweakJob = viewModelScope.launch(Dispatchers.Default) {
            val kp = slot.kitPad
            val pitchRatio = 2.0.pow(pitchDeltaSemis / 12.0).toFloat()
            val checkCancel: () -> Unit = { ensureActive() }

            val subDecayMult = sqrt(decayMult.toDouble()).toFloat()
            val subToneMult = sqrt(toneMult.toDouble()).toFloat()
            val toneTilt = toneMult - 1f

            val updatedKitPad: KitPad = when {
                kp.drumPatch != null -> {
                    val p = kp.drumPatch.copy(
                        articulation = articulation ?: kp.drumPatch.articulation,
                        pitchHz = kp.drumPatch.pitchHz * pitchRatio,
                        decayMs = kp.drumPatch.decayMs * decayMult,
                        noiseDecayMs = if (kp.drumPatch.noiseDecayMs > 0f) kp.drumPatch.noiseDecayMs * decayMult else 0f,
                        pitchDecayMs = kp.drumPatch.pitchDecayMs * subDecayMult,
                        filterDecayMs = kp.drumPatch.filterDecayMs * subDecayMult,
                        toneHz = kp.drumPatch.toneHz * toneMult,
                        filterEnvSemi = kp.drumPatch.filterEnvSemi + toneTilt * 10f,
                        drive = kp.drumPatch.drive + driveDelta,
                        bridgeMix = kp.drumPatch.bridgeMix + driveDelta * 0.25f,
                        transientPunch = kp.drumPatch.transientPunch + punchDelta,
                        snareSnappy = kp.drumPatch.snareSnappy + punchDelta * 0.6f,
                        sweep = kp.drumPatch.sweep + punchDelta * 0.35f,
                        resonance = kp.drumPatch.resonance + resDelta
                    ).validated()
                    kp.copy(drumPatch = p, pcm = ShortArray(0))
                }
                kp.sub808Patch != null -> {
                    val semiInt = pitchDeltaSemis.roundToInt()
                    val oldRoot = kp.sub808Patch.rootNote
                    val newRoot = (oldRoot + semiInt).coerceIn(Sub808Synth.MIN_NOTE, Sub808Synth.MAX_NOTE)
                    val oldGlideFrom = kp.sub808Patch.glideFromNote
                    val newGlideFrom = oldGlideFrom?.let { (it + semiInt).coerceIn(Sub808Synth.MIN_NOTE, Sub808Synth.MAX_NOTE) }
                    val p = kp.sub808Patch.copy(
                        rootNote = newRoot,
                        glideFromNote = newGlideFrom,
                        decayMs = kp.sub808Patch.decayMs * decayMult,
                        releaseMs = kp.sub808Patch.releaseMs * subDecayMult,
                        filterDecayMs = kp.sub808Patch.filterDecayMs * subDecayMult,
                        toneHz = kp.sub808Patch.toneHz * toneMult,
                        filterEnvSemi = kp.sub808Patch.filterEnvSemi + toneTilt * 10f,
                        secondHarmonic = kp.sub808Patch.secondHarmonic + toneTilt * 0.14f,
                        waveShapeMix = kp.sub808Patch.waveShapeMix + toneTilt * 0.12f,
                        drive = kp.sub808Patch.drive + driveDelta,
                        subHarmonicShape = (kp.sub808Patch.subHarmonicShape + driveDelta * 0.25f).coerceIn(0f, 1f),
                        transientPunch = kp.sub808Patch.transientPunch + punchDelta,
                        punchSemi = kp.sub808Patch.punchSemi + punchDelta * 12f,
                        clickLevel = kp.sub808Patch.clickLevel + punchDelta * 0.5f,
                        accent = if (kp.sub808Patch.accent > 0f || kp.sub808Patch.ladderFilter) {
                            (kp.sub808Patch.accent + punchDelta * 0.35f).coerceIn(0f, 1f)
                        } else kp.sub808Patch.accent,
                        resonance = kp.sub808Patch.resonance + resDelta
                    ).validated()
                    val updatedName = if (semiInt != 0) {
                        var nm = kp.name
                        if (oldGlideFrom != null && newGlideFrom != null) {
                            nm = nm.replace(
                                "${Sub808Synth.noteName(oldGlideFrom)}>${Sub808Synth.noteName(oldRoot)}",
                                "${Sub808Synth.noteName(newGlideFrom)}>${Sub808Synth.noteName(newRoot)}"
                            )
                        } else {
                            nm = nm.replace(Sub808Synth.noteName(oldRoot), Sub808Synth.noteName(newRoot))
                        }
                        nm
                    } else kp.name
                    kp.copy(name = updatedName, sub808Patch = p, pcm = ShortArray(0))
                }
                kp.fmPatch != null -> {
                    val nominalMidi = (69.0 + 12.0 * kotlin.math.log2(kp.fmPatch.carrierHz / 440.0)).roundToInt()
                    val namedNote = kp.name == "FMKick " + Sub808Synth.noteName(nominalMidi)
                    val p = kp.fmPatch.copy(
                        articulation = articulation ?: kp.fmPatch.articulation,
                        carrierHz = kp.fmPatch.carrierHz * pitchRatio,
                        decayMs = kp.fmPatch.decayMs * decayMult,
                        mod1DecayMs = kp.fmPatch.mod1DecayMs * subDecayMult,
                        mod2DecayMs = kp.fmPatch.mod2DecayMs * subDecayMult,
                        op4DecayMs = kp.fmPatch.op4DecayMs * subDecayMult,
                        fbDecayMs = kp.fmPatch.fbDecayMs * subDecayMult,
                        noiseDecayMs = if (subDecayMult == 1f) kp.fmPatch.noiseDecayMs
                            else (if (kp.fmPatch.noiseDecayMs > 0f) kp.fmPatch.noiseDecayMs else kp.fmPatch.decayMs) * subDecayMult,
                        toneHz = kp.fmPatch.toneHz * toneMult,
                        mod1Index = kp.fmPatch.mod1Index * subToneMult,
                        mod2Index = kp.fmPatch.mod2Index * subToneMult,
                        op4Index = if (kp.fmPatch.op4Index > 0f) kp.fmPatch.op4Index * subToneMult else 0f,
                        filterEnvSemi = kp.fmPatch.filterEnvSemi + toneTilt * 10f + resDelta * 2.5f,
                        drive = kp.fmPatch.drive + driveDelta,
                        feedback = kp.fmPatch.feedback + driveDelta * 0.25f,
                        transientPunch = kp.fmPatch.transientPunch + punchDelta,
                        transientIndexBoost = (kp.fmPatch.transientIndexBoost + punchDelta * 0.45f).coerceIn(0f, 1f),
                        pitchSweepSemi = if (kp.fmPatch.pitchSweepSemi >= 0f && punchDelta < 0f) {
                            (kp.fmPatch.pitchSweepSemi + punchDelta * 14f).coerceAtLeast(0f)
                        } else {
                            kp.fmPatch.pitchSweepSemi + punchDelta * 14f
                        },
                        resonance = kp.fmPatch.resonance + resDelta
                    ).validated()
                    val updatedName = if (namedNote && pitchRatio != 1f) {
                        val updatedMidi = (69.0 + 12.0 * kotlin.math.log2(p.carrierHz / 440.0)).roundToInt()
                        "FMKick " + Sub808Synth.noteName(updatedMidi)
                    } else kp.name
                    kp.copy(name = updatedName, fmPatch = p, pcm = ShortArray(0))
                }
                kp.modalPatch != null -> {
                    val nominalMidi = (69.0 + 12.0 * kotlin.math.log2(kp.modalPatch.fundamentalHz / 440.0)).roundToInt()
                    val notePrefix = listOf("MdlKick ", "Taiko ").firstOrNull {
                        kp.name == it + Sub808Synth.noteName(nominalMidi)
                    }
                    val p = kp.modalPatch.copy(
                        articulation = articulation ?: kp.modalPatch.articulation,
                        fundamentalHz = kp.modalPatch.fundamentalHz * pitchRatio,
                        decayMs = kp.modalPatch.decayMs * decayMult,
                        wireDecayMs = kp.modalPatch.wireDecayMs * subDecayMult,
                        toneHz = kp.modalPatch.toneHz * toneMult,
                        malletHardness = kp.modalPatch.malletHardness + toneTilt * 0.35f + punchDelta * 0.6f,
                        damping = kp.modalPatch.damping - toneTilt * 0.25f,
                        resonanceQ = kp.modalPatch.resonanceQ * subDecayMult * (1f + resDelta * 0.45f).coerceIn(0.55f, 1.8f),
                        drive = kp.modalPatch.drive + driveDelta,
                        waveguideFeedback = kp.modalPatch.waveguideFeedback + driveDelta * 0.04f,
                        transientPunch = kp.modalPatch.transientPunch + punchDelta,
                        pitchBendSemi = kp.modalPatch.pitchBendSemi + punchDelta * 6f
                    ).validated()
                    val updatedName = if (notePrefix != null && pitchRatio != 1f) {
                        val updatedMidi = (69.0 + 12.0 * kotlin.math.log2(p.fundamentalHz / 440.0)).roundToInt()
                        notePrefix + Sub808Synth.noteName(updatedMidi)
                    } else kp.name
                    kp.copy(name = updatedName, modalPatch = p, pcm = ShortArray(0))
                }
                kp.chipPatch != null -> {
                    val nominalMidi = (69.0 + 12.0 * kotlin.math.log2(kp.chipPatch.baseHz / 440.0)).roundToInt()
                    val notePrefix = listOf("DPCM ", "TriKick ", "PulseKick ").firstOrNull {
                        kp.name == it + Sub808Synth.noteName(nominalMidi)
                    }
                    val noiseOnly = kp.chipPatch.waveform.isNoiseOnly
                    val p = kp.chipPatch.copy(
                        articulation = articulation ?: kp.chipPatch.articulation,
                        baseHz = if (noiseOnly) kp.chipPatch.baseHz else kp.chipPatch.baseHz * pitchRatio,
                        decayMs = kp.chipPatch.decayMs * decayMult,
                        pitchDecayMs = kp.chipPatch.pitchDecayMs * subDecayMult,
                        toneHz = kp.chipPatch.toneHz * toneMult,
                        lfsrRateHz = kp.chipPatch.lfsrRateHz * subToneMult * (if (noiseOnly) pitchRatio else 1f),
                        filterEnvSemi = kp.chipPatch.filterEnvSemi + toneTilt * 10f,
                        drive = kp.chipPatch.drive + driveDelta,
                        transientPunch = kp.chipPatch.transientPunch + punchDelta,
                        pitchSweepSemi = kp.chipPatch.pitchSweepSemi + punchDelta * 14f,
                        resonance = kp.chipPatch.resonance + resDelta
                    ).validated()
                    val updatedName = if (notePrefix != null && pitchRatio != 1f) {
                        val updatedMidi = (69.0 + 12.0 * kotlin.math.log2(p.baseHz / 440.0)).roundToInt()
                        notePrefix + Sub808Synth.noteName(updatedMidi)
                    } else kp.name
                    kp.copy(name = updatedName, chipPatch = p, pcm = ShortArray(0))
                }
                kp.additivePatch != null -> {
                    val orig = kp.additivePatch
                    val nominalMidi = (69.0 + 12.0 * kotlin.math.log2(orig.fundamentalHz / 440.0)).roundToInt()
                    val namedNote = kp.name == "Add Kk " + Sub808Synth.noteName(nominalMidi)
                    val combCoupled = orig.combDepth > 0.02f || orig.spectralMode == AdditiveSpectralMode.COMB_PHASER
                    val formantCoupled = orig.formantDepth > 0.02f || orig.spectralMode == AdditiveSpectralMode.FORMANT_RESONANT
                    val stretchCoupled = orig.harmonicStretch > 0.05f || orig.spectralMode == AdditiveSpectralMode.COMB_PHASER
                    val nextStretch = if (stretchCoupled) {
                        val s = orig.harmonicStretch + driveDelta * 0.25f
                        if (orig.harmonicStretch >= 0f) s.coerceAtLeast(0f) else s
                    } else orig.harmonicStretch
                    val nextCoupling = if (orig.phaseCoupling > 0.01f || orig.spectralMode == AdditiveSpectralMode.METALLIC_INHARMONIC) {
                        (orig.phaseCoupling + driveDelta * 0.35f).coerceIn(0f, 1f)
                    } else orig.phaseCoupling
                    val nextSweep = if (kotlin.math.abs(orig.pitchSweepSemi) > 0.1f || orig.voice == DrumVoice.KICK || orig.voice == DrumVoice.TOM) {
                        val sw = orig.pitchSweepSemi + punchDelta * 12f
                        if (orig.pitchSweepSemi >= 0f) sw.coerceAtLeast(0f) else sw
                    } else orig.pitchSweepSemi
                    val p = orig.copy(
                        articulation = articulation ?: orig.articulation,
                        fundamentalHz = orig.fundamentalHz * pitchRatio,
                        decayMs = orig.decayMs * decayMult,
                        noiseDecayMs = orig.noiseDecayMs * subDecayMult,
                        toneHz = orig.toneHz * toneMult,
                        spectralTilt = orig.spectralTilt + toneTilt * 0.45f,
                        highPartialDecayExp = orig.highPartialDecayExp / subDecayMult.coerceIn(0.6f, 1.5f),
                        combDepth = if (combCoupled) orig.combDepth + resDelta * 0.14f else orig.combDepth,
                        formantCenter = if (formantCoupled) orig.formantCenter + resDelta * 1.1f else orig.formantCenter,
                        formantDepth = if (formantCoupled) orig.formantDepth + resDelta * 0.10f else orig.formantDepth,
                        drive = orig.drive + driveDelta,
                        harmonicStretch = nextStretch,
                        phaseCoupling = nextCoupling,
                        transientPunch = orig.transientPunch + punchDelta,
                        malletHardness = (orig.malletHardness + punchDelta * 0.45f).coerceIn(0f, 1f),
                        pitchSweepSemi = nextSweep,
                        resonance = orig.resonance + resDelta
                    ).validated()
                    val updatedName = if (namedNote && pitchRatio != 1f) {
                        val updatedMidi = (69.0 + 12.0 * kotlin.math.log2(p.fundamentalHz / 440.0)).roundToInt()
                        "Add Kk " + Sub808Synth.noteName(updatedMidi)
                    } else kp.name
                    kp.copy(name = updatedName, additivePatch = p, pcm = ShortArray(0))
                }
                kp.chordPatch != null -> {
                    val semiInt = pitchDeltaSemis.roundToInt()
                    val newRoot = (kp.chordPatch.rootMidi + semiInt).coerceIn(24, 84)
                    val p = kp.chordPatch.copy(
                        articulation = articulation ?: kp.chordPatch.articulation,
                        rootMidi = newRoot,
                        decayMs = kp.chordPatch.decayMs * decayMult,
                        filterDecayMs = kp.chordPatch.filterDecayMs * subDecayMult,
                        cutoffHz = kp.chordPatch.cutoffHz * toneMult,
                        filterEnvSemi = kp.chordPatch.filterEnvSemi + toneTilt * 10f,
                        chorusMix = (kp.chordPatch.chorusMix + toneTilt * 0.10f).coerceIn(0f, 1f),
                        drive = kp.chordPatch.drive + driveDelta,
                        tapeEchoMix = (kp.chordPatch.tapeEchoMix + driveDelta * 0.14f).coerceIn(0f, 0.85f),
                        transientPunch = kp.chordPatch.transientPunch + punchDelta,
                        pitchSweepSemi = kp.chordPatch.pitchSweepSemi + punchDelta * 6f,
                        resonance = kp.chordPatch.resonance + resDelta
                    ).validated()
                    val updatedName = if (semiInt != 0) {
                        replaceChordNoteToken(kp.name, kp.chordPatch.rootMidi, newRoot)
                    } else kp.name
                    kp.copy(name = updatedName, chordPatch = p, pcm = ShortArray(0))
                }
                kp.percPatch != null -> {
                    val p = kp.percPatch.copy(
                        articulation = handPercArticulation ?: kp.percPatch.articulation,
                        carrierHz = kp.percPatch.carrierHz * pitchRatio,
                        cavityHz = kp.percPatch.cavityHz * pitchRatio,
                        decayMs = kp.percPatch.decayMs * decayMult,
                        toneHz = kp.percPatch.toneHz * toneMult,
                        drive = kp.percPatch.drive + driveDelta,
                        slapSnap = kp.percPatch.slapSnap + punchDelta,
                        cavityMix = (kp.percPatch.cavityMix + resDelta * 0.08f).coerceIn(0f, 1f),
                        resonanceQ = kp.percPatch.resonanceQ + resDelta
                    ).validated()
                    val newName = if (pitchDeltaSemis != 0f) {
                        val oldMidi = (69.0 + 12.0 * kotlin.math.log2(kp.percPatch.carrierHz / 440.0)).roundToInt()
                        val newMidi = (69.0 + 12.0 * kotlin.math.log2(p.carrierHz / 440.0)).roundToInt()
                        replaceChordNoteToken(kp.name, oldMidi, newMidi)
                    } else kp.name
                    kp.copy(name = newName, percPatch = p, pcm = ShortArray(0))
                }
                kp.sfxPatch != null -> {
                    val p = kp.sfxPatch.copy(
                        carrierHz = kp.sfxPatch.carrierHz * pitchRatio,
                        modRateHz = kp.sfxPatch.modRateHz * (1f + toneTilt * 0.25f),
                        durationMs = kp.sfxPatch.durationMs * decayMult,
                        cutoffHz = kp.sfxPatch.cutoffHz * toneMult,
                        drive = kp.sfxPatch.drive + driveDelta,
                        springMix = (kp.sfxPatch.springMix + punchDelta).coerceIn(0f, 0.9f),
                        springDrip = (kp.sfxPatch.springDrip + punchDelta * 0.65f).coerceIn(0f, 1f),
                        tapeEchoMix = (kp.sfxPatch.tapeEchoMix + resDelta * 0.14f).coerceIn(0f, 0.85f),
                        filterEnvAmount = (kp.sfxPatch.filterEnvAmount + toneTilt * 0.35f).coerceIn(-1f, 1f),
                        resonanceQ = kp.sfxPatch.resonanceQ + resDelta
                    ).validated()
                    kp.copy(sfxPatch = p, pcm = ShortArray(0))
                }
                kp.bentPatch != null -> {
                    val p = kp.bentPatch.copy(
                        carrierHz = kp.bentPatch.carrierHz * pitchRatio,
                        decayMs = kp.bentPatch.decayMs * decayMult,
                        cutoffHz = kp.bentPatch.cutoffHz * toneMult,
                        formantHz = kp.bentPatch.formantHz * subToneMult,
                        drive = kp.bentPatch.drive + driveDelta,
                        clockStarve = (kp.bentPatch.clockStarve + driveDelta * 0.45f).coerceIn(0f, 1f),
                        bendIntensity = (kp.bentPatch.bendIntensity + punchDelta).coerceIn(0f, 1f),
                        resonanceQ = kp.bentPatch.resonanceQ + resDelta
                    ).validated()
                    val newName = if (pitchDeltaSemis != 0f) {
                        val oldMidi = (69.0 + 12.0 * kotlin.math.log2(kp.bentPatch.carrierHz / 440.0)).roundToInt()
                        val newMidi = (69.0 + 12.0 * kotlin.math.log2(p.carrierHz / 440.0)).roundToInt()
                        replaceChordNoteToken(kp.name, oldMidi, newMidi)
                    } else kp.name
                    kp.copy(name = newName, bentPatch = p, pcm = ShortArray(0))
                }
                kp.membranePatch != null -> {
                    val p = kp.membranePatch.copy(
                        fundamentalHz = kp.membranePatch.fundamentalHz * pitchRatio,
                        decayMs = kp.membranePatch.decayMs * decayMult,
                        cutoffHz = kp.membranePatch.cutoffHz * toneMult,
                        drive = kp.membranePatch.drive + driveDelta,
                        malletHardness = kp.membranePatch.malletHardness + punchDelta,
                        resonanceQ = kp.membranePatch.resonanceQ + resDelta
                    ).validated()
                    val newName = if (pitchDeltaSemis != 0f) {
                        val oldMidi = (69.0 + 12.0 * kotlin.math.log2(kp.membranePatch.fundamentalHz / 440.0)).roundToInt()
                        val newMidi = (69.0 + 12.0 * kotlin.math.log2(p.fundamentalHz / 440.0)).roundToInt()
                        replaceChordNoteToken(kp.name, oldMidi, newMidi)
                    } else kp.name
                    kp.copy(name = newName, membranePatch = p, pcm = ShortArray(0))
                }
                kp.brassPatch != null -> {
                    val semiInt = pitchDeltaSemis.roundToInt()
                    val newRoot = (kp.brassPatch.rootMidi + semiInt).coerceIn(24, 84)
                    val newName = if (semiInt != 0) replaceChordNoteToken(kp.name, kp.brassPatch.rootMidi, newRoot) else kp.name
                    val p = kp.brassPatch.copy(
                        rootMidi = newRoot,
                        decayMs = kp.brassPatch.decayMs * decayMult,
                        flareCutoffHz = kp.brassPatch.flareCutoffHz * toneMult,
                        drive = kp.brassPatch.drive + driveDelta,
                        lipBuzz = kp.brassPatch.lipBuzz + punchDelta,
                        brassiness = kp.brassPatch.brassiness + punchDelta,
                        resonanceQ = kp.brassPatch.resonanceQ + resDelta
                    ).validated()
                    kp.copy(name = newName, brassPatch = p, pcm = ShortArray(0))
                }
                kp.pluckPatch != null -> {
                    val semiInt = pitchDeltaSemis.roundToInt()
                    val newRoot = (kp.pluckPatch.rootMidi + semiInt).coerceIn(24, 88)
                    val newName = if (semiInt != 0) replaceChordNoteToken(kp.name, kp.pluckPatch.rootMidi, newRoot) else kp.name
                    val p = kp.pluckPatch.copy(
                        rootMidi = newRoot,
                        decayMs = kp.pluckPatch.decayMs * decayMult,
                        filterStartHz = kp.pluckPatch.filterStartHz * toneMult,
                        drive = kp.pluckPatch.drive + driveDelta,
                        filterDecayMs = kp.pluckPatch.filterDecayMs * (1f - punchDelta * 0.5f),
                        resonanceQ = kp.pluckPatch.resonanceQ + resDelta
                    ).validated()
                    kp.copy(name = newName, pluckPatch = p, pcm = ShortArray(0))
                }
                kp.clubStabPatch != null -> {
                    val semiInt = pitchDeltaSemis.roundToInt()
                    val newRoot = (kp.clubStabPatch.rootMidi + semiInt).coerceIn(28, 84)
                    val newName = if (semiInt != 0) replaceChordNoteToken(kp.name, kp.clubStabPatch.rootMidi, newRoot) else kp.name
                    val p = kp.clubStabPatch.copy(
                        rootMidi = newRoot,
                        decayMs = kp.clubStabPatch.decayMs * decayMult,
                        cutoffHz = kp.clubStabPatch.cutoffHz * toneMult,
                        drive = kp.clubStabPatch.drive + driveDelta,
                        pianoHammer = kp.clubStabPatch.pianoHammer + punchDelta,
                        resonanceQ = kp.clubStabPatch.resonanceQ + resDelta
                    ).validated()
                    kp.copy(name = newName, clubStabPatch = p, pcm = ShortArray(0))
                }
                kp.africanPercPatch != null -> {
                    val p = kp.africanPercPatch.copy(
                        fundamentalHz = kp.africanPercPatch.fundamentalHz * pitchRatio,
                        cavityHz = kp.africanPercPatch.cavityHz * pitchRatio,
                        decayMs = kp.africanPercPatch.decayMs * decayMult,
                        cutoffHz = kp.africanPercPatch.cutoffHz * toneMult,
                        drive = kp.africanPercPatch.drive + driveDelta,
                        buzzAmount = kp.africanPercPatch.buzzAmount + punchDelta,
                        resonanceQ = kp.africanPercPatch.resonanceQ + resDelta
                    ).validated()
                    val newName = if (pitchDeltaSemis != 0f) {
                        val oldMidi = (69.0 + 12.0 * kotlin.math.log2(kp.africanPercPatch.fundamentalHz / 440.0)).roundToInt()
                        val newMidi = (69.0 + 12.0 * kotlin.math.log2(p.fundamentalHz / 440.0)).roundToInt()
                        replaceChordNoteToken(kp.name, oldMidi, newMidi)
                    } else kp.name
                    kp.copy(name = newName, africanPercPatch = p, pcm = ShortArray(0))
                }
                kp.asianPercPatch != null -> {
                    val p = kp.asianPercPatch.copy(
                        fundamentalHz = kp.asianPercPatch.fundamentalHz * pitchRatio,
                        decayMs = kp.asianPercPatch.decayMs * decayMult,
                        cutoffHz = kp.asianPercPatch.cutoffHz * toneMult,
                        drive = kp.asianPercPatch.drive + driveDelta,
                        resonanceQ = kp.asianPercPatch.resonanceQ + resDelta
                    ).validated()
                    val newName = if (pitchDeltaSemis != 0f) {
                        val oldMidi = (69.0 + 12.0 * kotlin.math.log2(kp.asianPercPatch.fundamentalHz / 440.0)).roundToInt()
                        val newMidi = (69.0 + 12.0 * kotlin.math.log2(p.fundamentalHz / 440.0)).roundToInt()
                        replaceChordNoteToken(kp.name, oldMidi, newMidi)
                    } else kp.name
                    kp.copy(name = newName, asianPercPatch = p.withPunchDelta(punchDelta), pcm = ShortArray(0))
                }
                else -> {
                    tweakPadChannels(kp) { pcm -> tweakRawPcm(pcm, pitchRatio, decayMult, toneMult, driveDelta, checkCancel, resDelta) }
                }
            }

            ensureActive()
            val shaped = KitShaper.shapeKit(
                pads = listOf(updatedKitPad),
                dynamics = snap.dynamicsMode,
                tailLimit = snap.tailLimitMode,
                seed = (padIdx + 1) * 7919,
                masterColor = snap.masterColorMode,
                checkCancelled = checkCancel
            ).first()

            ensureActive()
            var updatedListForHistory: List<PadSlotUi>? = null
            _state.update { st ->
                val curPads = when (tab) {
                    1 -> st.sub808Pads
                    2 -> st.fmPads
                    3 -> st.modalPads
                    4 -> st.chipPads
                    5 -> st.additivePads
                    6 -> st.chordPads
                    7 -> st.percPads
                    9 -> st.sfxPads
                    10 -> st.bentPads
                    11 -> st.hybridPads
                    12 -> st.membranePads
                    13 -> st.brassPads
                    15 -> st.pluckPads
                    16 -> st.clubStabPads
                    17 -> st.africanPercPads
                    18 -> st.asianPercPads
                    20 -> st.collectorBanks.getOrNull(collectorBankIdx) ?: emptyList()
                    else -> st.drumPads
                }
                if (padIdx !in curPads.indices) return@update st
                val updatedPads = curPads.toMutableList().apply {
                    this[padIdx] = this[padIdx].copy(kitPad = shaped)
                }
                if (tab != 20) updatedListForHistory = updatedPads
                val msg = "TWK %02d: %s".format(Locale.ROOT, padIdx + 1, shaped.name.uppercase())
                when (tab) {
                    1 -> st.copy(sub808Pads = updatedPads, statusMessage = msg)
                    2 -> st.copy(fmPads = updatedPads, statusMessage = msg)
                    3 -> st.copy(modalPads = updatedPads, statusMessage = msg)
                    4 -> st.copy(chipPads = updatedPads, statusMessage = msg)
                    5 -> st.copy(additivePads = updatedPads, statusMessage = msg)
                    6 -> st.copy(chordPads = updatedPads, statusMessage = msg)
                    7 -> st.copy(percPads = updatedPads, statusMessage = msg)
                    9 -> st.copy(sfxPads = updatedPads, statusMessage = msg)
                    10 -> st.copy(bentPads = updatedPads, statusMessage = msg)
                    11 -> st.copy(hybridPads = updatedPads, statusMessage = msg)
                    12 -> st.copy(membranePads = updatedPads, statusMessage = msg)
                    13 -> st.copy(brassPads = updatedPads, statusMessage = msg)
                    15 -> st.copy(pluckPads = updatedPads, statusMessage = msg)
                    16 -> st.copy(clubStabPads = updatedPads, statusMessage = msg)
                    17 -> st.copy(africanPercPads = updatedPads, statusMessage = msg)
                    18 -> st.copy(asianPercPads = updatedPads, statusMessage = msg)
                    20 -> {
                        val banks = st.collectorBanks.toMutableList()
                        if (collectorBankIdx in banks.indices) banks[collectorBankIdx] = updatedPads
                        st.copy(collectorBanks = banks, statusMessage = msg)
                    }
                    else -> st.copy(drumPads = updatedPads, statusMessage = msg)
                }
            }
            updatedListForHistory?.let { list ->
                when (tab) {
                    1 -> sub808History.updateCurrentPads(list)
                    2 -> fmHistory.updateCurrentPads(list)
                    3 -> modalHistory.updateCurrentPads(list)
                    4 -> chipHistory.updateCurrentPads(list)
                    5 -> additiveHistory.updateCurrentPads(list)
                    6 -> chordHistory.updateCurrentPads(list)
                    7 -> percHistory.updateCurrentPads(list)
                    9 -> sfxHistory.updateCurrentPads(list)
                    10 -> bentHistory.updateCurrentPads(list)
                    11 -> hybridHistory.updateCurrentPads(list)
                    12 -> membraneHistory.updateCurrentPads(list)
                    13 -> brassHistory.updateCurrentPads(list)
                    15 -> pluckHistory.updateCurrentPads(list)
                    16 -> clubStabHistory.updateCurrentPads(list)
                    17 -> africanPercHistory.updateCurrentPads(list)
                    18 -> asianPercHistory.updateCurrentPads(list)
                    else -> drumHistory.updateCurrentPads(list)
                }
            }
            previewPlayer.play(shaped.pcm, muteGroup = shaped.muteGroup)
            persistAsync()
        }
    }

    fun toggleSelectedPadMuteGroup() {
        val snap = _state.value
        if (!isPadGridTab(snap.activeTab)) return
        val tab = snap.activeTab
        val collectorBankIdx = if (tab == 20) snap.activeCollectorBankIndex else -1
        val padIdx = snap.selectedPadIndex.coerceIn(0, 15)
        val slot = snap.activePads.getOrNull(padIdx) ?: return
        if (slot.isEmptyCollectorSlot()) return
        val family = if (slot.kitPad.sub808Patch != null || slot.kitPad.chordPatch != null || slot.kitPad.clubStabPatch != null || slot.kitPad.brassPatch != null || slot.kitPad.pluckPatch != null) ChokeGroups.BASS else ChokeGroups.HATS
        val nextMg = if (slot.kitPad.muteGroup > 0) 0 else family
        val updatedPad = slot.kitPad.copy(muteGroup = nextMg)
        var updatedListForHistory: List<PadSlotUi>? = null
        _state.update { st ->
            val curPads = when (tab) {
                1 -> st.sub808Pads
                2 -> st.fmPads
                3 -> st.modalPads
                4 -> st.chipPads
                5 -> st.additivePads
                6 -> st.chordPads
                7 -> st.percPads
                9 -> st.sfxPads
                10 -> st.bentPads
                11 -> st.hybridPads
                12 -> st.membranePads
                13 -> st.brassPads
                15 -> st.pluckPads
                16 -> st.clubStabPads
                17 -> st.africanPercPads
                18 -> st.asianPercPads
                20 -> st.collectorBanks.getOrNull(collectorBankIdx) ?: emptyList()
                else -> st.drumPads
            }
            if (padIdx !in curPads.indices) return@update st
            val updatedPads = curPads.toMutableList().apply {
                this[padIdx] = this[padIdx].copy(kitPad = updatedPad)
            }
            if (tab != 20) updatedListForHistory = updatedPads
            val mgLabel = if (nextMg > 0) "MG$nextMg CHOKE" else "FREE"
            val msg = "PAD %02d -> %s".format(Locale.ROOT, padIdx + 1, mgLabel)
            when (tab) {
                1 -> st.copy(sub808Pads = updatedPads, statusMessage = msg)
                2 -> st.copy(fmPads = updatedPads, statusMessage = msg)
                3 -> st.copy(modalPads = updatedPads, statusMessage = msg)
                4 -> st.copy(chipPads = updatedPads, statusMessage = msg)
                5 -> st.copy(additivePads = updatedPads, statusMessage = msg)
                6 -> st.copy(chordPads = updatedPads, statusMessage = msg)
                7 -> st.copy(percPads = updatedPads, statusMessage = msg)
                9 -> st.copy(sfxPads = updatedPads, statusMessage = msg)
                10 -> st.copy(bentPads = updatedPads, statusMessage = msg)
                11 -> st.copy(hybridPads = updatedPads, statusMessage = msg)
                12 -> st.copy(membranePads = updatedPads, statusMessage = msg)
                13 -> st.copy(brassPads = updatedPads, statusMessage = msg)
                15 -> st.copy(pluckPads = updatedPads, statusMessage = msg)
                16 -> st.copy(clubStabPads = updatedPads, statusMessage = msg)
                17 -> st.copy(africanPercPads = updatedPads, statusMessage = msg)
                18 -> st.copy(asianPercPads = updatedPads, statusMessage = msg)
                20 -> {
                    val banks = st.collectorBanks.toMutableList()
                    if (collectorBankIdx in banks.indices) banks[collectorBankIdx] = updatedPads
                    st.copy(collectorBanks = banks, statusMessage = msg)
                }
                else -> st.copy(drumPads = updatedPads, statusMessage = msg)
            }
        }
        updatedListForHistory?.let { list ->
            when (tab) {
                1 -> sub808History.updateCurrentPads(list)
                2 -> fmHistory.updateCurrentPads(list)
                3 -> modalHistory.updateCurrentPads(list)
                4 -> chipHistory.updateCurrentPads(list)
                5 -> additiveHistory.updateCurrentPads(list)
                6 -> chordHistory.updateCurrentPads(list)
                7 -> percHistory.updateCurrentPads(list)
                9 -> sfxHistory.updateCurrentPads(list)
                10 -> bentHistory.updateCurrentPads(list)
                11 -> hybridHistory.updateCurrentPads(list)
                12 -> membraneHistory.updateCurrentPads(list)
                13 -> brassHistory.updateCurrentPads(list)
                15 -> pluckHistory.updateCurrentPads(list)
                16 -> clubStabHistory.updateCurrentPads(list)
                17 -> africanPercHistory.updateCurrentPads(list)
                18 -> asianPercHistory.updateCurrentPads(list)
                else -> drumHistory.updateCurrentPads(list)
            }
        }
        previewPlayer.play(updatedPad.pcm, muteGroup = updatedPad.muteGroup)
        persistAsync()
    }

    /** Cycles [AdditiveSpectralMode] on the selected pad if it uses `[ADD]`. */
    fun cycleSelectedPadAdditiveMode() = transformSelectedPadPatch { kp ->
        val p = kp.additivePatch ?: return@transformSelectedPadPatch null
        val modes = AdditiveSpectralMode.entries
        val nextMode = modes[(modes.indexOf(p.spectralMode) + 1) % modes.size]
        val nextPatch = p.copy(spectralMode = nextMode).validated()
        kp.copy(additivePatch = nextPatch, pcm = ShortArray(0)) to "ADD MODE -> ${nextMode.label.uppercase()}"
    }

    /** Cycles formant depth on the selected pad if it uses `[ADD]`. */
    fun cycleSelectedPadAddFormant() = transformSelectedPadPatch { kp ->
        val p = kp.additivePatch ?: return@transformSelectedPadPatch null
        val steps = listOf(0.0f, 0.42f, 0.80f)
        val curIdx = steps.indexOfFirst { abs(it - p.formantDepth) < 0.14f }
        val next = steps[(if (curIdx >= 0) curIdx + 1 else 1) % steps.size]
        val nextPatch = p.copy(formantDepth = next).validated()
        kp.copy(additivePatch = nextPatch, pcm = ShortArray(0)) to "ADD FORMANT -> ${(next * 100f).roundToInt()}%"
    }

    /** Cycles odd/even harmonic balance on the selected pad if it uses `[ADD]`. */
    fun cycleSelectedPadAddOddEven() = transformSelectedPadPatch { kp ->
        val p = kp.additivePatch ?: return@transformSelectedPadPatch null
        val steps = listOf(0.0f, -0.70f, 0.70f)
        val curIdx = steps.indexOfFirst { abs(it - p.oddEvenBalance) < 0.25f }
        val next = steps[(if (curIdx >= 0) curIdx + 1 else 1) % steps.size]
        val nextPatch = p.copy(oddEvenBalance = next).validated()
        val label = when {
            next < -0.3f -> "ODD"
            next > 0.3f -> "EVEN"
            else -> "BAL"
        }
        kp.copy(additivePatch = nextPatch, pcm = ShortArray(0)) to "ADD HARM -> $label"
    }

    /** Cycles [PolyStackTimbre] on the selected pad if it uses `[CRD]`. */
    fun cycleSelectedPadChordTimbre() = transformSelectedPadPatch { kp ->
        val p = kp.chordPatch ?: return@transformSelectedPadPatch null
        val timbres = PolyStackTimbre.entries
        val nextTimbre = timbres[(timbres.indexOf(p.timbre) + 1) % timbres.size]
        val nextPatch = p.copy(timbre = nextTimbre).validated()
        kp.copy(chordPatch = nextPatch, pcm = ShortArray(0)) to "CRD TIMB -> ${nextTimbre.shortLabel.uppercase()}"
    }

    private fun replaceChordNoteToken(name: String, oldMidi: Int, newMidi: Int): String {
        val oldFull = Sub808Synth.noteName(oldMidi)
        val newFull = Sub808Synth.noteName(newMidi)
        val oldStem = oldFull.dropLast(1)
        val newStem = newFull.dropLast(1)
        val parts = name.split(' ').toMutableList()
        val lastIdx = parts.lastIndex
        if (lastIdx < 0) return newStem
        val tail = parts[lastIdx]
        parts[lastIdx] = when {
            tail.startsWith(oldFull) -> newFull + tail.removePrefix(oldFull)
            tail.startsWith(oldStem) -> newStem + tail.removePrefix(oldStem)
            else -> tail
        }
        return parts.joinToString(" ")
    }

    /** Cycles [ChordQuality] on the selected pad if it uses `[CRD]`. */
    fun cycleSelectedPadChordQuality() = transformSelectedPadPatch { kp ->
        val p = kp.chordPatch ?: return@transformSelectedPadPatch null
        val qualities = ChordQuality.entries
        val nextQuality = qualities[(qualities.indexOf(p.quality) + 1) % qualities.size]
        val nextPatch = p.copy(quality = nextQuality).validated()
        val parts = kp.name.split(' ').toMutableList()
        val lastIdx = parts.lastIndex
        val noteFull = Sub808Synth.noteName(p.rootMidi)
        val noteStem = noteFull.dropLast(1)
        val updatedName = if (lastIdx >= 0) {
            val tail = parts[lastIdx]
            parts[lastIdx] = when {
                p.quality.shortLabel.isNotEmpty() && tail.endsWith(p.quality.shortLabel) ->
                    tail.dropLast(p.quality.shortLabel.length) + nextQuality.shortLabel
                tail.startsWith(noteFull) -> "$noteFull${nextQuality.shortLabel}"
                else -> "$noteStem${nextQuality.shortLabel}"
            }
            parts.joinToString(" ")
        } else {
            "$noteStem${nextQuality.shortLabel}"
        }
        kp.copy(name = updatedName, chordPatch = nextPatch, pcm = ShortArray(0)) to "CRD QUAL -> ${nextQuality.shortLabel.uppercase()}"
    }

    /** Cycles chord inversion on the selected pad if it uses `[CRD]`. */
    fun cycleSelectedPadChordInversion() = transformSelectedPadPatch { kp ->
        val p = kp.chordPatch ?: return@transformSelectedPadPatch null
        val inversions = listOf(0, 1, 2, -1, -2)
        val idx = inversions.indexOf(p.inversion)
        val nextInv = inversions[(if (idx >= 0) idx + 1 else 0) % inversions.size]
        val nextPatch = p.copy(inversion = nextInv).validated()
        val invLabel = if (nextInv >= 0) "+$nextInv" else "$nextInv"
        kp.copy(chordPatch = nextPatch, pcm = ShortArray(0)) to "CRD INV -> $invLabel"
    }

    /** Cycles RE-201 tape echo wet mix on the selected pad if it uses `[CRD]`. */
    fun cycleSelectedPadChordEcho() = transformSelectedPadPatch { kp ->
        val p = kp.chordPatch ?: return@transformSelectedPadPatch null
        val steps = listOf(0.0f, 0.28f, 0.50f, 0.72f)
        val curIdx = steps.indexOfFirst { abs(it - p.tapeEchoMix) < 0.10f }
        val next = steps[(if (curIdx >= 0) curIdx + 1 else 1) % steps.size]
        val nextPatch = p.copy(tapeEchoMix = next).validated()
        kp.copy(chordPatch = nextPatch, pcm = ShortArray(0)) to "CRD ECHO -> ${(next * 100f).roundToInt()}%"
    }

    /** Cycles note onset strum & articulation gesture (incl. BACKWARD swell) on `[CRD]`. */
    fun cycleSelectedPadChordStrum() = transformSelectedPadPatch { kp ->
        val p = kp.chordPatch ?: return@transformSelectedPadPatch null
        val steps = listOf(0.0f to VoiceArticulation.STANDARD, 9.0f to VoiceArticulation.STANDARD, 18.0f to VoiceArticulation.SLAP, 0.0f to VoiceArticulation.BACKWARD)
        val curIdx = steps.indexOfFirst { abs(it.first - p.strumMs) < 3.5f && it.second == p.articulation }
        val (nextStrum, nextArt) = steps[(if (curIdx >= 0) curIdx + 1 else 1) % steps.size]
        val nextPatch = p.copy(strumMs = nextStrum, articulation = nextArt).validated()
        val msg = if (nextArt == VoiceArticulation.BACKWARD) "CRD REVERSE SWELL" else "CRD STRUM -> ${nextStrum.roundToInt()}MS"
        kp.copy(chordPatch = nextPatch, pcm = ShortArray(0)) to msg
    }

    /** Toggles open Drop-2+4 spread voicing on the selected pad if it uses `[CRD]`. */
    fun toggleSelectedPadChordSpread() = transformSelectedPadPatch { kp ->
        val p = kp.chordPatch ?: return@transformSelectedPadPatch null
        val nextSpread = !p.spreadVoicing
        val nextPatch = p.copy(spreadVoicing = nextSpread).validated()
        kp.copy(chordPatch = nextPatch, pcm = ShortArray(0)) to (if (nextSpread) "CRD VOICING -> SPREAD" else "CRD VOICING -> CLOSE")
    }

    /** Cycles octave register (`36..72`) on the selected pad if it uses `[CRD]`. */
    fun cycleSelectedPadChordOctave() = transformSelectedPadPatch { kp ->
        val p = kp.chordPatch ?: return@transformSelectedPadPatch null
        val pc = ((p.rootMidi % 12) + 12) % 12
        val octaves = listOf(36 + pc, 48 + pc, 60 + pc).filter { it in 24..84 }
        val curIdx = octaves.indexOfFirst { abs(it - p.rootMidi) <= 2 }
        val nextMidi = octaves[(if (curIdx >= 0) curIdx + 1 else 0) % octaves.size]
        val nextPatch = p.copy(rootMidi = nextMidi).validated()
        val updatedName = replaceChordNoteToken(kp.name, p.rootMidi, nextMidi)
        kp.copy(name = updatedName, chordPatch = nextPatch, pcm = ShortArray(0)) to "CRD OCT -> ${Sub808Synth.noteName(nextMidi)}"
    }

    private fun transformSelectedPadPatch(
        transform: (KitPad) -> Pair<KitPad, String>?
    ) {
        val snap = _state.value
        if (!isPadGridTab(snap.activeTab)) return
        val tab = snap.activeTab
        val collectorBankIdx = if (tab == 20) snap.activeCollectorBankIndex else -1
        val padIdx = snap.selectedPadIndex.coerceIn(0, 15)
        val slot = snap.activePads.getOrNull(padIdx) ?: return
        if (slot.isEmptyCollectorSlot()) return

        tweakJob?.cancel()
        tweakJob = viewModelScope.launch(Dispatchers.Default) {
            val checkCancel: () -> Unit = { ensureActive() }
            val (updatedKitPad, label) = transform(slot.kitPad) ?: return@launch
            ensureActive()
            val shaped = KitShaper.shapeKit(
                pads = listOf(updatedKitPad),
                dynamics = snap.dynamicsMode,
                tailLimit = snap.tailLimitMode,
                seed = (padIdx + 1) * 7919,
                masterColor = snap.masterColorMode,
                checkCancelled = checkCancel
            ).first()
                ensureActive()
                var updatedListForHistory: List<PadSlotUi>? = null
                _state.update { st ->
                    val curPads = when (tab) {
                        1 -> st.sub808Pads
                        2 -> st.fmPads
                        3 -> st.modalPads
                        4 -> st.chipPads
                        5 -> st.additivePads
                        6 -> st.chordPads
                        7 -> st.percPads
                        9 -> st.sfxPads
                        10 -> st.bentPads
                        11 -> st.hybridPads
                        12 -> st.membranePads
                        13 -> st.brassPads
                        15 -> st.pluckPads
                        16 -> st.clubStabPads
                        17 -> st.africanPercPads
                        18 -> st.asianPercPads
                        20 -> st.collectorBanks.getOrNull(collectorBankIdx) ?: emptyList()
                        else -> st.drumPads
                    }
                    if (padIdx !in curPads.indices) return@update st
                    val updatedPads = curPads.toMutableList().apply {
                        this[padIdx] = this[padIdx].copy(kitPad = shaped)
                    }
                    if (tab != 20) updatedListForHistory = updatedPads
                    val msg = "PAD %02d %s".format(Locale.ROOT, padIdx + 1, label)
                    when (tab) {
                        1 -> st.copy(sub808Pads = updatedPads, statusMessage = msg)
                        2 -> st.copy(fmPads = updatedPads, statusMessage = msg)
                        3 -> st.copy(modalPads = updatedPads, statusMessage = msg)
                        4 -> st.copy(chipPads = updatedPads, statusMessage = msg)
                        5 -> st.copy(additivePads = updatedPads, statusMessage = msg)
                        6 -> st.copy(chordPads = updatedPads, statusMessage = msg)
                        7 -> st.copy(percPads = updatedPads, statusMessage = msg)
                        9 -> st.copy(sfxPads = updatedPads, statusMessage = msg)
                        10 -> st.copy(bentPads = updatedPads, statusMessage = msg)
                        11 -> st.copy(hybridPads = updatedPads, statusMessage = msg)
                        12 -> st.copy(membranePads = updatedPads, statusMessage = msg)
                        13 -> st.copy(brassPads = updatedPads, statusMessage = msg)
                        15 -> st.copy(pluckPads = updatedPads, statusMessage = msg)
                        16 -> st.copy(clubStabPads = updatedPads, statusMessage = msg)
                        17 -> st.copy(africanPercPads = updatedPads, statusMessage = msg)
                        18 -> st.copy(asianPercPads = updatedPads, statusMessage = msg)
                        20 -> {
                            val banks = st.collectorBanks.toMutableList()
                            if (collectorBankIdx in banks.indices) banks[collectorBankIdx] = updatedPads
                            st.copy(collectorBanks = banks, statusMessage = msg)
                        }
                        else -> st.copy(drumPads = updatedPads, statusMessage = msg)
                    }
                }
                updatedListForHistory?.let { list ->
                    when (tab) {
                        1 -> sub808History.updateCurrentPads(list)
                        2 -> fmHistory.updateCurrentPads(list)
                        3 -> modalHistory.updateCurrentPads(list)
                        4 -> chipHistory.updateCurrentPads(list)
                        5 -> additiveHistory.updateCurrentPads(list)
                        6 -> chordHistory.updateCurrentPads(list)
                        7 -> percHistory.updateCurrentPads(list)
                        9 -> sfxHistory.updateCurrentPads(list)
                        10 -> bentHistory.updateCurrentPads(list)
                        11 -> hybridHistory.updateCurrentPads(list)
                        12 -> membraneHistory.updateCurrentPads(list)
                        13 -> brassHistory.updateCurrentPads(list)
                        15 -> pluckHistory.updateCurrentPads(list)
                        16 -> clubStabHistory.updateCurrentPads(list)
                        17 -> africanPercHistory.updateCurrentPads(list)
                        18 -> asianPercHistory.updateCurrentPads(list)
                        else -> drumHistory.updateCurrentPads(list)
                    }
                }
                previewPlayer.play(shaped.pcm, muteGroup = shaped.muteGroup)
                persistAsync()
        }
    }

    fun rerollSelectedPad() {
        val snap = _state.value
        val tab = snap.activeTab.takeIf { it in 0..18 } ?: return
        val padIdx = snap.selectedPadIndex.coerceIn(0, 15)
        tweakJob?.cancel()
        tweakJob = viewModelScope.launch(Dispatchers.Default) {
            val rng = Random(System.nanoTime())
            val checkCancel: () -> Unit = { ensureActive() }
            val activeSet = setOf(padIdx)
            val generatedKit = when (tab) {
                1 -> Sub808KitGenerator.generateRandom808Kit(snap.resolved808Genre, snap.rootNote, snap.selectedScale, rng, activeSet, checkCancel)
                2 -> FmDrumSynth.generateRandomFmKit(snap.resolvedFmGenre, snap.rootNote, snap.selectedScale, rng, activeSet, checkCancel)
                3 -> ModalDrumSynth.generateRandomModalKit(snap.resolvedModalGenre, snap.rootNote, snap.selectedScale, rng, activeSet, checkCancel)
                4 -> ChipDrumSynth.generateRandomChipKit(snap.resolvedChipGenre, snap.rootNote, snap.selectedScale, rng, activeSet, checkCancel)
                5 -> AdditiveDrumSynth.generateRandomAdditiveKit(snap.resolvedAdditiveGenre, snap.rootNote, snap.selectedScale, rng, activeSet, checkCancel)
                6 -> ChordStabSynth.generateRandomChordKit(snap.resolvedChordGenre, snap.rootNote, snap.selectedScale, rng, activeSet, checkCancel)
                7 -> HandPercSynth.generateRandomPercKit(snap.resolvedPercGenre, snap.rootNote, snap.selectedScale, rng, activeSet, checkCancel)
                9 -> DubSirenSynth.generateRandomSfxKit(snap.resolvedSfxGenre, snap.rootNote, snap.selectedScale, rng, activeSet, checkCancel)
                10 -> CircuitBentSynth.generateRandomBentKit(snap.resolvedBentGenre, snap.rootNote, snap.selectedScale, rng, activeSet, checkCancel)
                11 -> HybridKitGenerator.generateRandomHybridKit(snap.resolvedHybridGenre, snap.rootNote, snap.selectedScale, rng, activeSet, checkCancel)
                12 -> MembraneDrumSynth.generateRandomMembraneKit(snap.resolvedMembraneGenre, snap.rootNote, snap.selectedScale, rng, activeSet, checkCancel)
                13 -> BrassHornSynth.generateRandomBrassKit(snap.resolvedBrassGenre, snap.rootNote, snap.selectedScale, rng, activeSet, checkCancel)
                15 -> SuperPluckSynth.generateRandomPluckKit(snap.resolvedPluckGenre, snap.rootNote, snap.selectedScale, rng, activeSet, checkCancel)
                16 -> ClubStabSynth.generateRandomClubStabKit(snap.resolvedClubStabGenre, snap.rootNote, snap.selectedScale, rng, activeSet, checkCancel)
                17 -> AfricanPercSynth.generateRandomAfricanPercKit(snap.resolvedAfricanPercGenre, snap.rootNote, snap.selectedScale, rng, activeSet, checkCancel)
                18 -> AsianPercSynth.generateRandomAsianPercKit(snap.resolvedAsianPercGenre, snap.rootNote, snap.selectedScale, rng, activeSet, checkCancel)
                else -> KitGenerator.generateRandomKit(snap.resolvedDrumGenre, snap.rootNote, snap.selectedScale, rng, activeSet, checkCancel)
            }
            val rawPad = generatedKit.getOrNull(padIdx) ?: return@launch
            ensureActive()
            val shaped = KitShaper.shapeKit(
                pads = listOf(rawPad),
                dynamics = snap.dynamicsMode,
                tailLimit = snap.tailLimitMode,
                seed = rng.nextInt(),
                masterColor = snap.masterColorMode,
                checkCancelled = checkCancel
            ).first()
            ensureActive()
            var updatedListForHistory: List<PadSlotUi>? = null
            _state.update { st ->
                val curPads = when (tab) {
                    1 -> st.sub808Pads
                    2 -> st.fmPads
                    3 -> st.modalPads
                    4 -> st.chipPads
                    5 -> st.additivePads
                    6 -> st.chordPads
                    7 -> st.percPads
                    9 -> st.sfxPads
                    10 -> st.bentPads
                    11 -> st.hybridPads
                    12 -> st.membranePads
                    13 -> st.brassPads
                    15 -> st.pluckPads
                    16 -> st.clubStabPads
                    17 -> st.africanPercPads
                    18 -> st.asianPercPads
                    else -> st.drumPads
                }
                if (padIdx !in curPads.indices) return@update st
                val updatedPads = curPads.toMutableList().apply {
                    this[padIdx] = this[padIdx].copy(kitPad = shaped)
                }
                updatedListForHistory = updatedPads
                val msg = "REROLL %02d: %s".format(Locale.ROOT, padIdx + 1, shaped.name.uppercase())
                when (tab) {
                    1 -> st.copy(sub808Pads = updatedPads, statusMessage = msg)
                    2 -> st.copy(fmPads = updatedPads, statusMessage = msg)
                    3 -> st.copy(modalPads = updatedPads, statusMessage = msg)
                    4 -> st.copy(chipPads = updatedPads, statusMessage = msg)
                    5 -> st.copy(additivePads = updatedPads, statusMessage = msg)
                    6 -> st.copy(chordPads = updatedPads, statusMessage = msg)
                    7 -> st.copy(percPads = updatedPads, statusMessage = msg)
                    9 -> st.copy(sfxPads = updatedPads, statusMessage = msg)
                    10 -> st.copy(bentPads = updatedPads, statusMessage = msg)
                    11 -> st.copy(hybridPads = updatedPads, statusMessage = msg)
                    12 -> st.copy(membranePads = updatedPads, statusMessage = msg)
                    13 -> st.copy(brassPads = updatedPads, statusMessage = msg)
                    15 -> st.copy(pluckPads = updatedPads, statusMessage = msg)
                    16 -> st.copy(clubStabPads = updatedPads, statusMessage = msg)
                    17 -> st.copy(africanPercPads = updatedPads, statusMessage = msg)
                    18 -> st.copy(asianPercPads = updatedPads, statusMessage = msg)
                    else -> st.copy(drumPads = updatedPads, statusMessage = msg)
                }
            }
            updatedListForHistory?.let { list ->
                when (tab) {
                    1 -> sub808History.updateCurrentPads(list)
                    2 -> fmHistory.updateCurrentPads(list)
                    3 -> modalHistory.updateCurrentPads(list)
                    4 -> chipHistory.updateCurrentPads(list)
                    5 -> additiveHistory.updateCurrentPads(list)
                    6 -> chordHistory.updateCurrentPads(list)
                    7 -> percHistory.updateCurrentPads(list)
                    9 -> sfxHistory.updateCurrentPads(list)
                    10 -> bentHistory.updateCurrentPads(list)
                    11 -> hybridHistory.updateCurrentPads(list)
                    12 -> membraneHistory.updateCurrentPads(list)
                    13 -> brassHistory.updateCurrentPads(list)
                    15 -> pluckHistory.updateCurrentPads(list)
                    16 -> clubStabHistory.updateCurrentPads(list)
                    17 -> africanPercHistory.updateCurrentPads(list)
                    18 -> asianPercHistory.updateCurrentPads(list)
                    else -> drumHistory.updateCurrentPads(list)
                }
            }
            previewPlayer.play(shaped.pcm, muteGroup = shaped.muteGroup)
            persistAsync()
        }
    }

    fun mutateSelectedPad() {
        val snap = _state.value
        if (!isPadGridTab(snap.activeTab)) return
        val tab = snap.activeTab
        val collectorBankIdx = if (tab == 20) snap.activeCollectorBankIndex else -1
        val padIdx = snap.selectedPadIndex.coerceIn(0, 15)
        val slot = snap.activePads.getOrNull(padIdx) ?: return
        if (slot.isEmptyCollectorSlot()) return
        tweakJob?.cancel()
        tweakJob = viewModelScope.launch(Dispatchers.Default) {
            val rng = Random(System.nanoTime())
            val kp = slot.kitPad
            val checkCancel: () -> Unit = { ensureActive() }
            fun drift(lo: Double = 0.90, hi: Double = 1.10): Float = rng.nextDouble(lo, hi).toFloat()
            fun delta(span: Double = 0.08): Float = rng.nextDouble(-span, span).toFloat()
            val newSeed = (rng.nextLong() and 0x7FFFFFFF).toInt()

            val mutatedPad: KitPad = when {
                kp.drumPatch != null -> {
                    val p = kp.drumPatch.copy(
                        pitchHz = kp.drumPatch.pitchHz * drift(0.93, 1.07),
                        decayMs = kp.drumPatch.decayMs * drift(0.86, 1.16),
                        noiseDecayMs = if (kp.drumPatch.noiseDecayMs > 0f) kp.drumPatch.noiseDecayMs * drift(0.86, 1.16) else 0f,
                        sweep = kp.drumPatch.sweep + delta(0.09),
                        toneHz = kp.drumPatch.toneHz * drift(0.86, 1.16),
                        resonance = kp.drumPatch.resonance * drift(0.90, 1.12),
                        filterEnvSemi = kp.drumPatch.filterEnvSemi + rng.nextDouble(-4.0, 4.0).toFloat(),
                        bridgeMix = kp.drumPatch.bridgeMix + delta(0.10),
                        drive = kp.drumPatch.drive + delta(0.08),
                        transientPunch = kp.drumPatch.transientPunch + delta(0.10),
                        snareSnappy = kp.drumPatch.snareSnappy + delta(0.10),
                        clapSpreadMs = kp.drumPatch.clapSpreadMs * drift(0.90, 1.12),
                        seed = newSeed
                    ).validated()
                    kp.copy(drumPatch = p, pcm = ShortArray(0))
                }
                kp.sub808Patch != null -> {
                    val p = kp.sub808Patch.copy(
                        tuneCents = kp.sub808Patch.tuneCents + rng.nextDouble(-12.0, 12.0).toFloat(),
                        decayMs = kp.sub808Patch.decayMs * drift(0.86, 1.16),
                        releaseMs = kp.sub808Patch.releaseMs * drift(0.88, 1.14),
                        toneHz = kp.sub808Patch.toneHz * drift(0.86, 1.16),
                        resonance = kp.sub808Patch.resonance * drift(0.90, 1.12),
                        filterEnvSemi = kp.sub808Patch.filterEnvSemi + rng.nextDouble(-4.0, 4.0).toFloat(),
                        secondHarmonic = kp.sub808Patch.secondHarmonic + delta(0.08),
                        thirdHarmonic = kp.sub808Patch.thirdHarmonic + delta(0.06),
                        subOsc = kp.sub808Patch.subOsc + delta(0.08),
                        subHarmonicShape = kp.sub808Patch.subHarmonicShape + delta(0.08),
                        waveShapeMix = kp.sub808Patch.waveShapeMix + delta(0.10),
                        detuneCents = if (kp.sub808Patch.detuneCents > 0f) kp.sub808Patch.detuneCents * drift(0.85, 1.18) else 0f,
                        accent = if (kp.sub808Patch.accent > 0f || kp.sub808Patch.ladderFilter) kp.sub808Patch.accent + delta(0.10) else 0f,
                        drive = kp.sub808Patch.drive + delta(0.08),
                        punchSemi = kp.sub808Patch.punchSemi + rng.nextDouble(-2.5, 2.5).toFloat(),
                        transientPunch = kp.sub808Patch.transientPunch + delta(0.10)
                    ).validated()
                    kp.copy(sub808Patch = p, pcm = ShortArray(0))
                }
                kp.fmPatch != null -> {
                    val nominalMidi = (69.0 + 12.0 * kotlin.math.log2(kp.fmPatch.carrierHz / 440.0)).roundToInt()
                    val namedNote = kp.name == "FMKick " + Sub808Synth.noteName(nominalMidi)
                    val p = kp.fmPatch.copy(
                        carrierHz = if (namedNote) kp.fmPatch.carrierHz else kp.fmPatch.carrierHz * drift(0.94, 1.06),
                        decayMs = kp.fmPatch.decayMs * drift(0.86, 1.16),
                        mod1Index = kp.fmPatch.mod1Index * drift(0.84, 1.18),
                        mod1DecayMs = kp.fmPatch.mod1DecayMs * drift(0.86, 1.16),
                        mod2Index = kp.fmPatch.mod2Index * drift(0.84, 1.18),
                        mod2DecayMs = kp.fmPatch.mod2DecayMs * drift(0.86, 1.16),
                        op4Index = if (kp.fmPatch.op4Index > 0f) kp.fmPatch.op4Index * drift(0.85, 1.18) else 0f,
                        feedback = kp.fmPatch.feedback + delta(0.09),
                        pitchSweepSemi = if (kp.fmPatch.pitchSweepSemi != 0f ||
                            kp.fmPatch.voice in setOf(DrumVoice.KICK, DrumVoice.TOM, DrumVoice.SNARE, DrumVoice.PERC)
                        ) {
                            val drifted = kp.fmPatch.pitchSweepSemi + rng.nextDouble(-3.5, 3.5).toFloat()
                            if (kp.fmPatch.pitchSweepSemi >= 0f) drifted.coerceAtLeast(0f) else drifted
                        } else {
                            0f
                        },
                        toneHz = kp.fmPatch.toneHz * drift(0.86, 1.16),
                        drive = kp.fmPatch.drive + delta(0.08),
                        opDetuneCents = (kp.fmPatch.opDetuneCents + rng.nextDouble(-2.5, 4.0).toFloat()).coerceIn(0f, 35f),
                        transientIndexBoost = (kp.fmPatch.transientIndexBoost + delta(0.16)).coerceIn(0f, 1f),
                        seed = newSeed
                    ).validated()
                    kp.copy(fmPatch = p, pcm = ShortArray(0))
                }
                kp.modalPatch != null -> {
                    val nominalMidi = (69.0 + 12.0 * kotlin.math.log2(kp.modalPatch.fundamentalHz / 440.0)).roundToInt()
                    val namedNote = listOf("MdlKick ", "Taiko ").any {
                        kp.name == it + Sub808Synth.noteName(nominalMidi)
                    }
                    val p = kp.modalPatch.copy(
                        fundamentalHz = if (namedNote) kp.modalPatch.fundamentalHz else kp.modalPatch.fundamentalHz * drift(0.94, 1.06),
                        decayMs = kp.modalPatch.decayMs * drift(0.86, 1.16),
                        resonanceQ = kp.modalPatch.resonanceQ * drift(0.88, 1.14),
                        malletHardness = kp.modalPatch.malletHardness + delta(0.10),
                        damping = kp.modalPatch.damping + delta(0.08),
                        strikePosition = kp.modalPatch.strikePosition + delta(0.06),
                        pitchBendSemi = kp.modalPatch.pitchBendSemi + rng.nextDouble(-2.5, 2.5).toFloat(),
                        waveguideMix = if (kp.modalPatch.waveguideMix > 0f) kp.modalPatch.waveguideMix + delta(0.08) else 0f,
                        shellRoomMix = kp.modalPatch.shellRoomMix + delta(0.06),
                        toneHz = kp.modalPatch.toneHz * drift(0.86, 1.16),
                        drive = kp.modalPatch.drive + delta(0.08),
                        seed = newSeed
                    ).validated()
                    kp.copy(modalPatch = p, pcm = ShortArray(0))
                }
                kp.chipPatch != null -> {
                    val nominalMidi = (69.0 + 12.0 * kotlin.math.log2(kp.chipPatch.baseHz / 440.0)).roundToInt()
                    val namedNote = listOf("DPCM ", "TriKick ", "PulseKick ").any {
                        kp.name == it + Sub808Synth.noteName(nominalMidi)
                    }
                    val p = kp.chipPatch.copy(
                        baseHz = if (namedNote || kp.chipPatch.waveform.isNoiseOnly) kp.chipPatch.baseHz else kp.chipPatch.baseHz * drift(0.94, 1.06),
                        decayMs = kp.chipPatch.decayMs * drift(0.86, 1.16),
                        pitchSweepSemi = kp.chipPatch.pitchSweepSemi + rng.nextDouble(-3.5, 3.5).toFloat(),
                        lfsrRateHz = kp.chipPatch.lfsrRateHz * drift(0.86, 1.16),
                        ringModRatio = kp.chipPatch.ringModRatio * drift(0.92, 1.08),
                        filterEnvSemi = kp.chipPatch.filterEnvSemi + rng.nextDouble(-4.0, 4.0).toFloat(),
                        toneHz = kp.chipPatch.toneHz * drift(0.86, 1.16),
                        drive = kp.chipPatch.drive + delta(0.08),
                        seed = newSeed
                    ).validated()
                    kp.copy(chipPatch = p, pcm = ShortArray(0))
                }
                kp.additivePatch != null -> {
                    val orig = kp.additivePatch
                    val nominalMidi = (69.0 + 12.0 * kotlin.math.log2(orig.fundamentalHz / 440.0)).roundToInt()
                    val namedNote = kp.name == "Add Kk " + Sub808Synth.noteName(nominalMidi)
                    val isTunedVoice = orig.voice == DrumVoice.COWBELL ||
                        orig.voice == DrumVoice.TOM ||
                        orig.voice == DrumVoice.PERC ||
                        (orig.voice == DrumVoice.CYMBAL && orig.fundamentalHz < 320f)
                    val nextHz = when {
                        namedNote -> orig.fundamentalHz
                        isTunedVoice -> orig.fundamentalHz * drift(0.985, 1.015)
                        else -> orig.fundamentalHz * drift(0.94, 1.06)
                    }
                    val nextStretch = when {
                        orig.voice == DrumVoice.KICK && kotlin.math.abs(orig.harmonicStretch) < 0.01f -> 0f
                        kotlin.math.abs(orig.harmonicStretch) < 0.08f -> (orig.harmonicStretch + delta(0.025)).coerceAtLeast(0f)
                        else -> orig.harmonicStretch + delta(0.09)
                    }
                    val formantActive = orig.formantDepth > 0.02f || orig.spectralMode == AdditiveSpectralMode.FORMANT_RESONANT
                    val combActive = orig.combDepth > 0.02f || orig.spectralMode == AdditiveSpectralMode.COMB_PHASER
                    val p = orig.copy(
                        fundamentalHz = nextHz,
                        decayMs = orig.decayMs * drift(0.86, 1.16),
                        harmonicStretch = nextStretch,
                        oddEvenBalance = orig.oddEvenBalance + delta(0.18),
                        spectralTilt = orig.spectralTilt + delta(0.10),
                        highPartialDecayExp = orig.highPartialDecayExp * drift(0.85, 1.18),
                        formantCenter = if (formantActive) orig.formantCenter + rng.nextDouble(-1.2, 1.2).toFloat() else orig.formantCenter,
                        formantDepth = if (formantActive) orig.formantDepth + delta(0.16) else orig.formantDepth,
                        formantSweep = if (kotlin.math.abs(orig.formantSweep) > 0.05f || orig.spectralMode == AdditiveSpectralMode.FORMANT_RESONANT) {
                            orig.formantSweep + rng.nextDouble(-1.5, 1.5).toFloat()
                        } else 0f,
                        combDepth = if (combActive) orig.combDepth + delta(0.12) else orig.combDepth,
                        spectralShiftHz = if (kotlin.math.abs(orig.spectralShiftHz) > 1f) orig.spectralShiftHz + rng.nextDouble(-18.0, 18.0).toFloat() else 0f,
                        toneHz = orig.toneHz * drift(0.86, 1.16),
                        drive = orig.drive + delta(0.08),
                        partialBloomMs = if (orig.partialBloomMs > 1f || orig.voice == DrumVoice.CYMBAL) {
                            (orig.partialBloomMs + rng.nextDouble(-10.0, 14.0).toFloat()).coerceIn(0f, 180f)
                        } else 0f,
                        phaseCoupling = if (orig.phaseCoupling > 0.01f || orig.spectralMode == AdditiveSpectralMode.METALLIC_INHARMONIC) {
                            (orig.phaseCoupling + delta(0.14)).coerceIn(0f, 1f)
                        } else 0f,
                        malletHardness = (orig.malletHardness + delta(0.16)).coerceIn(0f, 1f),
                        seed = newSeed
                    ).validated()
                    kp.copy(additivePatch = p, pcm = ShortArray(0))
                }
                kp.chordPatch != null -> {
                    val semiShift = if (rng.nextFloat() < 0.25f) listOf(-2, 2, -5, 5, 7).random(rng) else 0
                    val newRoot = (kp.chordPatch.rootMidi + semiShift).coerceIn(24, 84)
                    val p = kp.chordPatch.copy(
                        rootMidi = newRoot,
                        decayMs = kp.chordPatch.decayMs * drift(0.84, 1.18),
                        unisonDetuneCents = kp.chordPatch.unisonDetuneCents * drift(0.82, 1.20),
                        chorusMix = kp.chordPatch.chorusMix + delta(0.14),
                        tapeEchoMix = kp.chordPatch.tapeEchoMix + delta(0.10),
                        wowFlutter = kp.chordPatch.wowFlutter + delta(0.08),
                        strumMs = (kp.chordPatch.strumMs + rng.nextDouble(-3.5, 4.5).toFloat()).coerceIn(0f, 24f),
                        spreadVoicing = if (rng.nextFloat() < 0.2f) !kp.chordPatch.spreadVoicing else kp.chordPatch.spreadVoicing,
                        cutoffHz = kp.chordPatch.cutoffHz * drift(0.85, 1.18),
                        resonance = kp.chordPatch.resonance + delta(0.35),
                        filterEnvSemi = kp.chordPatch.filterEnvSemi + rng.nextDouble(-5.0, 5.0).toFloat(),
                        drive = kp.chordPatch.drive + delta(0.08),
                        seed = newSeed
                    ).validated()
                    val updatedName = if (semiShift != 0) {
                        replaceChordNoteToken(kp.name, kp.chordPatch.rootMidi, newRoot)
                    } else kp.name
                    kp.copy(name = updatedName, chordPatch = p, pcm = ShortArray(0))
                }
                kp.percPatch != null -> {
                    val isRigidTuned = kp.percPatch.body in setOf(
                        HandPercBody.CLAVE_WOOD, HandPercBody.CAMPANA_AGOGO, HandPercBody.SURDO_TAMBORA
                    )
                    val isSkinBend = kp.percPatch.body in setOf(
                        HandPercBody.CONGA, HandPercBody.BONGO, HandPercBody.SURDO_TAMBORA,
                        HandPercBody.CUICA, HandPercBody.PANDEIRO_FRAME, HandPercBody.TIMBALE, HandPercBody.CAJON
                    )
                    val pitchDrift = if (isRigidTuned) drift(0.97, 1.03) else drift(0.93, 1.07)
                    val p = kp.percPatch.copy(
                        carrierHz = kp.percPatch.carrierHz * pitchDrift,
                        decayMs = kp.percPatch.decayMs * drift(0.84, 1.18),
                        cavityHz = kp.percPatch.cavityHz * pitchDrift,
                        cavityMix = kp.percPatch.cavityMix + delta(0.12),
                        squeezeSemi = if (kp.percPatch.squeezeSemi != 0f && isSkinBend) {
                            val drifted = kp.percPatch.squeezeSemi + rng.nextDouble(-1.8, 1.8).toFloat()
                            if (kp.percPatch.squeezeSemi > 0f) drifted.coerceAtLeast(0.2f) else drifted
                        } else kp.percPatch.squeezeSemi,
                        slapSnap = kp.percPatch.slapSnap + delta(0.15),
                        beadDensity = kp.percPatch.beadDensity + delta(0.14),
                        toneHz = kp.percPatch.toneHz * drift(0.85, 1.18),
                        drive = kp.percPatch.drive + delta(0.08),
                        seed = newSeed
                    ).validated()
                    kp.copy(percPatch = p, pcm = ShortArray(0))
                }
                kp.sfxPatch != null -> {
                    val p = kp.sfxPatch.copy(
                        carrierHz = kp.sfxPatch.carrierHz * drift(0.84, 1.18),
                        modRateHz = kp.sfxPatch.modRateHz * drift(0.75, 1.32),
                        durationMs = kp.sfxPatch.durationMs * drift(0.85, 1.18),
                        springMix = kp.sfxPatch.springMix + delta(0.14),
                        springDrip = kp.sfxPatch.springDrip + delta(0.18),
                        tapeEchoMix = kp.sfxPatch.tapeEchoMix + delta(0.12),
                        cutoffHz = kp.sfxPatch.cutoffHz * drift(0.85, 1.18),
                        filterEnvAmount = kp.sfxPatch.filterEnvAmount + delta(0.22),
                        drive = kp.sfxPatch.drive + delta(0.09),
                        lfoShape = if (rng.nextFloat() < 0.25f) SirenLfoShape.entries[rng.nextInt(SirenLfoShape.entries.size)] else kp.sfxPatch.lfoShape,
                        echoMode = if (rng.nextFloat() < 0.25f) SpaceEchoMode.entries[rng.nextInt(SpaceEchoMode.entries.size)] else kp.sfxPatch.echoMode,
                        seed = newSeed
                    ).validated()
                    kp.copy(sfxPatch = p, pcm = ShortArray(0))
                }
                kp.bentPatch != null -> {
                    val nominalMidi = (69.0 + 12.0 * kotlin.math.log2(kp.bentPatch.carrierHz / 440.0)).roundToInt()
                    val namedNote = listOf("Speak ", "Droop ", "XOR ", "Cap ", "Glitch ", "BitArp ", "Bent ").any {
                        kp.name == it + Sub808Synth.noteName(nominalMidi)
                    }
                    val p = kp.bentPatch.copy(
                        carrierHz = if (namedNote) kp.bentPatch.carrierHz else kp.bentPatch.carrierHz * drift(.82, 1.22),
                        clockStarve = kp.bentPatch.clockStarve + delta(0.16),
                        bendIntensity = kp.bentPatch.bendIntensity + delta(0.16),
                        formantHz = kp.bentPatch.formantHz * drift(0.85, 1.18),
                        dutyCycle = kp.bentPatch.dutyCycle + delta(0.12),
                        sputter = kp.bentPatch.sputter + delta(0.14),
                        subMix = kp.bentPatch.subMix + delta(0.10),
                        glitchSlewMs = kp.bentPatch.glitchSlewMs * drift(0.80, 1.25),
                        decayMs = kp.bentPatch.decayMs * drift(0.84, 1.18),
                        cutoffHz = kp.bentPatch.cutoffHz * drift(0.84, 1.20),
                        resonanceQ = kp.bentPatch.resonanceQ + delta(0.45),
                        drive = kp.bentPatch.drive + delta(0.10),
                        seed = newSeed
                    ).validated()
                    kp.copy(bentPatch = p, pcm = ShortArray(0))
                }
                kp.membranePatch != null -> {
                    val p = kp.membranePatch.copy(
                        fundamentalHz = kp.membranePatch.fundamentalHz * drift(0.92, 1.09),
                        strikeRadius = kp.membranePatch.strikeRadius + delta(0.14),
                        tensionBloom = kp.membranePatch.tensionBloom + delta(0.14),
                        decayMs = kp.membranePatch.decayMs * drift(0.85, 1.18),
                        cutoffHz = kp.membranePatch.cutoffHz * drift(0.85, 1.18),
                        drive = kp.membranePatch.drive + delta(0.10),
                        malletHardness = kp.membranePatch.malletHardness + delta(0.12),
                        seed = newSeed
                    ).validated()
                    kp.copy(membranePatch = p, pcm = ShortArray(0))
                }
                kp.brassPatch != null -> {
                    val p = kp.brassPatch.copy(
                        lipBuzz = kp.brassPatch.lipBuzz + delta(0.14),
                        brassiness = kp.brassPatch.brassiness + delta(0.16),
                        scoopSemis = kp.brassPatch.scoopSemis + delta(0.6),
                        sectionDetuneCents = kp.brassPatch.sectionDetuneCents * drift(0.82, 1.22),
                        decayMs = kp.brassPatch.decayMs * drift(0.85, 1.18),
                        flareCutoffHz = kp.brassPatch.flareCutoffHz * drift(0.85, 1.18),
                        roomMix = kp.brassPatch.roomMix + delta(0.06),
                        drive = kp.brassPatch.drive + delta(0.10),
                        seed = newSeed
                    ).validated()
                    kp.copy(brassPatch = p, pcm = ShortArray(0))
                }
                kp.pluckPatch != null -> {
                    val p = kp.pluckPatch.copy(
                        detuneCents = kp.pluckPatch.detuneCents * drift(0.82, 1.22),
                        filterDecayMs = kp.pluckPatch.filterDecayMs * drift(0.82, 1.22),
                        filterStartHz = kp.pluckPatch.filterStartHz * drift(0.84, 1.20),
                        decayMs = kp.pluckPatch.decayMs * drift(0.85, 1.18),
                        pickPosition = kp.pluckPatch.pickPosition + delta(0.06),
                        roomMix = kp.pluckPatch.roomMix + delta(0.05),
                        drive = kp.pluckPatch.drive + delta(0.10),
                        seed = newSeed
                    ).validated()
                    kp.copy(pluckPatch = p, pcm = ShortArray(0))
                }
                kp.clubStabPatch != null -> {
                    val p = kp.clubStabPatch.copy(
                        organMix = kp.clubStabPatch.organMix + delta(0.14),
                        pianoHammer = kp.clubStabPatch.pianoHammer + delta(0.14),
                        slapEchoMix = kp.clubStabPatch.slapEchoMix + delta(0.10),
                        chorusMix = kp.clubStabPatch.chorusMix + delta(0.10),
                        compPump = kp.clubStabPatch.compPump + delta(0.08),
                        decayMs = kp.clubStabPatch.decayMs * drift(0.86, 1.18),
                        cutoffHz = kp.clubStabPatch.cutoffHz * drift(0.84, 1.20),
                        drive = kp.clubStabPatch.drive + delta(0.10),
                        seed = newSeed
                    ).validated()
                    kp.copy(clubStabPatch = p, pcm = ShortArray(0))
                }
                kp.africanPercPatch != null -> {
                    val isPitchedAfr = kp.africanPercPatch.voiceType in setOf(
                        AfricanPercVoice.BALAFON_BAR, AfricanPercVoice.MBIRA_TINE,
                        AfricanPercVoice.GANKOGUI_BELL, AfricanPercVoice.LOG_DRUM
                    )
                    val pitchDrift = if (isPitchedAfr) drift(0.985, 1.015) else drift(0.94, 1.06)
                    val p = kp.africanPercPatch.copy(
                        fundamentalHz = kp.africanPercPatch.fundamentalHz * pitchDrift,
                        cavityHz = kp.africanPercPatch.cavityHz * pitchDrift,
                        decayMs = kp.africanPercPatch.decayMs * drift(0.84, 1.18),
                        pitchBendSemi = if (kp.africanPercPatch.pitchBendSemi != 0f) {
                            val d = kp.africanPercPatch.pitchBendSemi * drift(0.85, 1.15)
                            if (kp.africanPercPatch.pitchBendSemi > 0f) d.coerceAtLeast(0.2f) else d
                        } else 0f,
                        rattleDensity = if (kp.africanPercPatch.voiceType in setOf(AfricanPercVoice.SHEKERE_RATTLE, AfricanPercVoice.DJEMBE_FLAM)) {
                            kp.africanPercPatch.rattleDensity + delta(0.14)
                        } else kp.africanPercPatch.rattleDensity,
                        cutoffHz = kp.africanPercPatch.cutoffHz * drift(0.84, 1.20),
                        drive = kp.africanPercPatch.drive + delta(0.10),
                        buzzAmount = kp.africanPercPatch.buzzAmount + delta(0.14),
                        resonanceQ = kp.africanPercPatch.resonanceQ + delta(0.5),
                        seed = newSeed
                    ).validated()
                    kp.copy(africanPercPatch = p, pcm = ShortArray(0))
                }
                kp.asianPercPatch != null -> {
                    val orig = kp.asianPercPatch
                    val isTunedRigid = orig.voiceType in setOf(
                        AsianPercVoice.GAMELAN_BRONZE,
                        AsianPercVoice.MOKUGYO_WOOD,
                        AsianPercVoice.TAIKO_RIM,
                        AsianPercVoice.HYOSHIGI_CLACK
                    )
                    val pitchDrift = if (isTunedRigid) drift(0.985, 1.015) else drift(0.94, 1.06)
                    val nextGlide = if (kotlin.math.abs(orig.pitchGlideSemi) > 0.05f) {
                        val d = orig.pitchGlideSemi + delta(1.4)
                        if (orig.pitchGlideSemi > 0f) d.coerceAtLeast(0.2f) else d.coerceAtMost(-0.2f)
                    } else 0f
                    val p = orig.copy(
                        fundamentalHz = orig.fundamentalHz * pitchDrift,
                        decayMs = orig.decayMs * drift(0.84, 1.18),
                        cutoffHz = orig.cutoffHz * drift(0.84, 1.20),
                        drive = orig.drive + delta(0.10),
                        ombakBeatHz = if (orig.supportsOmbak) (orig.ombakBeatHz + delta(1.6)).coerceIn(0f, 16f) else orig.ombakBeatHz,
                        brightness = orig.brightness + delta(0.12),
                        barrelResonance = if (orig.barrelResonance > 0.02f) orig.barrelResonance + delta(0.10) else orig.barrelResonance,
                        pitchGlideSemi = nextGlide,
                        resonanceQ = orig.resonanceQ + delta(0.5),
                        seed = newSeed
                    ).validated()
                    kp.copy(asianPercPatch = p, pcm = ShortArray(0))
                }
                else -> {
                    val pitch = drift(0.95, 1.05)
                    val decay = drift(0.90, 1.10)
                    val tone = drift(0.90, 1.10)
                    val drive = delta(0.06)
                    tweakPadChannels(kp) { pcm -> tweakRawPcm(pcm, pitch, decay, tone, drive, checkCancel) }
                }
            }
            ensureActive()
            val shaped = KitShaper.shapeKit(
                pads = listOf(mutatedPad),
                dynamics = snap.dynamicsMode,
                tailLimit = snap.tailLimitMode,
                seed = newSeed,
                masterColor = snap.masterColorMode,
                checkCancelled = checkCancel
            ).first()
            ensureActive()
            var updatedListForHistory: List<PadSlotUi>? = null
            _state.update { st ->
                val curPads = when (tab) {
                    1 -> st.sub808Pads
                    2 -> st.fmPads
                    3 -> st.modalPads
                    4 -> st.chipPads
                    5 -> st.additivePads
                    6 -> st.chordPads
                    7 -> st.percPads
                    9 -> st.sfxPads
                    10 -> st.bentPads
                    11 -> st.hybridPads
                    12 -> st.membranePads
                    13 -> st.brassPads
                    15 -> st.pluckPads
                    16 -> st.clubStabPads
                    17 -> st.africanPercPads
                    18 -> st.asianPercPads
                    20 -> st.collectorBanks.getOrNull(collectorBankIdx) ?: emptyList()
                    else -> st.drumPads
                }
                if (padIdx !in curPads.indices) return@update st
                val updatedPads = curPads.toMutableList().apply {
                    this[padIdx] = this[padIdx].copy(kitPad = shaped)
                }
                if (tab != 20) updatedListForHistory = updatedPads
                val msg = "MUTATE %02d: %s".format(Locale.ROOT, padIdx + 1, shaped.name.uppercase())
                when (tab) {
                    1 -> st.copy(sub808Pads = updatedPads, statusMessage = msg)
                    2 -> st.copy(fmPads = updatedPads, statusMessage = msg)
                    3 -> st.copy(modalPads = updatedPads, statusMessage = msg)
                    4 -> st.copy(chipPads = updatedPads, statusMessage = msg)
                    5 -> st.copy(additivePads = updatedPads, statusMessage = msg)
                    6 -> st.copy(chordPads = updatedPads, statusMessage = msg)
                    7 -> st.copy(percPads = updatedPads, statusMessage = msg)
                    9 -> st.copy(sfxPads = updatedPads, statusMessage = msg)
                    10 -> st.copy(bentPads = updatedPads, statusMessage = msg)
                    11 -> st.copy(hybridPads = updatedPads, statusMessage = msg)
                    12 -> st.copy(membranePads = updatedPads, statusMessage = msg)
                    13 -> st.copy(brassPads = updatedPads, statusMessage = msg)
                    15 -> st.copy(pluckPads = updatedPads, statusMessage = msg)
                    16 -> st.copy(clubStabPads = updatedPads, statusMessage = msg)
                    17 -> st.copy(africanPercPads = updatedPads, statusMessage = msg)
                    18 -> st.copy(asianPercPads = updatedPads, statusMessage = msg)
                    20 -> {
                        val banks = st.collectorBanks.toMutableList()
                        if (collectorBankIdx in banks.indices) banks[collectorBankIdx] = updatedPads
                        st.copy(collectorBanks = banks, statusMessage = msg)
                    }
                    else -> st.copy(drumPads = updatedPads, statusMessage = msg)
                }
            }
            updatedListForHistory?.let { list ->
                when (tab) {
                    1 -> sub808History.updateCurrentPads(list)
                    2 -> fmHistory.updateCurrentPads(list)
                    3 -> modalHistory.updateCurrentPads(list)
                    4 -> chipHistory.updateCurrentPads(list)
                    5 -> additiveHistory.updateCurrentPads(list)
                    6 -> chordHistory.updateCurrentPads(list)
                    7 -> percHistory.updateCurrentPads(list)
                    9 -> sfxHistory.updateCurrentPads(list)
                    10 -> bentHistory.updateCurrentPads(list)
                    11 -> hybridHistory.updateCurrentPads(list)
                    12 -> membraneHistory.updateCurrentPads(list)
                    13 -> brassHistory.updateCurrentPads(list)
                    15 -> pluckHistory.updateCurrentPads(list)
                    16 -> clubStabHistory.updateCurrentPads(list)
                    17 -> africanPercHistory.updateCurrentPads(list)
                    18 -> asianPercHistory.updateCurrentPads(list)
                    else -> drumHistory.updateCurrentPads(list)
                }
            }
            previewPlayer.play(shaped.pcm, muteGroup = shaped.muteGroup)
            persistAsync()
        }
    }

    private fun tweakPadChannels(pad: KitPad, process: (ShortArray) -> ShortArray): KitPad {
        val stereo = pad.stereoPcm ?: return pad.copy(pcm = process(pad.pcm))
        val left = process(ShortArray(stereo.size / 2) { stereo[it * 2] })
        val right = process(ShortArray(stereo.size / 2) { stereo[it * 2 + 1] })
        val interleaved = ShortArray(left.size * 2) { if (it % 2 == 0) left[it / 2] else right[it / 2] }
        val mono = ShortArray(left.size) { ((left[it].toInt() + right[it]) / 2).toShort() }
        return pad.copy(pcm = mono, stereoPcm = interleaved)
    }

    private fun tweakRawPcm(
        pcm: ShortArray,
        pitchRatio: Float,
        decayMult: Float,
        toneMult: Float,
        driveDelta: Float,
        checkCancelled: () -> Unit,
        resDelta: Float = 0f
    ): ShortArray {
        if (pcm.isEmpty()) return pcm
        var buf = if (pitchRatio != 1f) {
            val srcRate = (DrumSynth.SAMPLE_RATE * pitchRatio).roundToInt().coerceIn(8000, 192000)
            AudioDecoder.resampleLinear(pcm, channels = 1, srcRate = srcRate, dstRate = DrumSynth.SAMPLE_RATE)
        } else {
            pcm.copyOf()
        }
        if (buf.isEmpty()) return pcm

        if (decayMult < 0.99f) {
            val newLen = (buf.size * decayMult).roundToInt().coerceIn(minOf(1200, buf.size), buf.size)
            buf = buf.copyOf(newLen)
            val fadeLen = (newLen * 0.28).roundToInt().coerceAtLeast(16).coerceAtMost(newLen)
            val start = newLen - fadeLen
            for (i in 0 until fadeLen) {
                val env = 0.5 * (1.0 + cos(PI * i.toDouble() / fadeLen))
                buf[start + i] = (buf[start + i] * env).roundToInt().coerceIn(-32767, 32767).toShort()
            }
        } else if (decayMult > 1.01f) {
            for (i in buf.indices) {
                val tNorm = i.toDouble() / buf.size
                val boost = 1.0 + (decayMult - 1.0) * 1.4 * tNorm
                val s = (buf[i] / 32768.0) * boost
                buf[i] = (SynthAudioCommon.softLimit(s) * 32767.0).roundToInt().coerceIn(-32767, 32767).toShort()
            }
        }

        if (toneMult < 0.99f || toneMult > 1.01f) {
            val filter = if (toneMult < 1f) {
                BiquadFilter(5500.0, DrumSynth.SAMPLE_RATE, highPass = false)
            } else {
                BiquadFilter(320.0, DrumSynth.SAMPLE_RATE, highPass = true)
            }
            for (i in buf.indices) {
                if (i % 2048 == 0) checkCancelled()
                val x = buf[i] / 32768.0
                val y = if (toneMult < 1f) filter.process(x) else (x * 0.65 + filter.process(x) * 0.55)
                buf[i] = (SynthAudioCommon.softLimit(y) * 32767.0).roundToInt().coerceIn(-32767, 32767).toShort()
            }
        }

        if (driveDelta != 0f) {
            val drv = (driveDelta * 2.5).coerceIn(-0.4, 0.8)
            for (i in buf.indices) {
                if (i % 2048 == 0) checkCancelled()
                val x = buf[i] / 32768.0
                val y = if (drv > 0.0) {
                    SynthAudioCommon.saturate(x, drv, DriveCharacter.TAPE_WARMTH)
                } else {
                    x * (1.0 + drv * 0.5)
                }
                buf[i] = (SynthAudioCommon.softLimit(y) * 32767.0).roundToInt().coerceIn(-32767, 32767).toShort()
            }
        }

        if (abs(resDelta) > 0.01f) {
            if (resDelta > 0f) {
                val resFilter = ResonantSvf(1200.0, (1.1 + resDelta * 3.2).coerceIn(1.0, 5.0), DrumSynth.SAMPLE_RATE)
                for (i in buf.indices) {
                    if (i % 2048 == 0) checkCancelled()
                    val x = buf[i] / 32768.0
                    val y = x * 0.72 + resFilter.process(x) * 0.36
                    buf[i] = (SynthAudioCommon.softLimit(y) * 32767.0).roundToInt().coerceIn(-32767, 32767).toShort()
                }
            } else {
                val dampFilter = BiquadFilter(9000.0, DrumSynth.SAMPLE_RATE, highPass = false)
                for (i in buf.indices) {
                    if (i % 2048 == 0) checkCancelled()
                    val x = buf[i] / 32768.0
                    val y = x * 0.55 + dampFilter.process(x) * 0.45
                    buf[i] = (SynthAudioCommon.softLimit(y) * 32767.0).roundToInt().coerceIn(-32767, 32767).toShort()
                }
            }
        }

        buf[0] = 0
        buf[buf.lastIndex] = 0
        return AudioDecoder.matchHeadroom(buf, targetRmsDbfs = -15f)
    }


    // === CUSTOM USER KIT VAULT & COMPACT PATCH SHARE CODES ===

    private fun GeneratorUiState.hybridHybridGenreSafe(): String = resolvedHybridGenre.name

    fun buildActiveKitShareCode(): String = buildActiveKitShareCode(_state.value)

    private fun buildActiveKitShareCode(current: GeneratorUiState): String {
        if (current.activeTab !in 0..18) return ""
        val (tag, genreName, seed) = when (current.activeTab) {
            1 -> Triple("808", current.resolved808Genre.name, current.sub808SeedHex)
            2 -> Triple("FM", current.resolvedFmGenre.name, current.fmSeedHex)
            3 -> Triple("MDL", current.resolvedModalGenre.name, current.modalSeedHex)
            4 -> Triple("CHP", current.resolvedChipGenre.name, current.chipSeedHex)
            5 -> Triple("ADD", current.resolvedAdditiveGenre.name, current.additiveSeedHex)
            6 -> Triple("CRD", current.resolvedChordGenre.name, current.chordSeedHex)
            7 -> Triple("LAT", current.resolvedPercGenre.name, current.percSeedHex)
            9 -> Triple("SFX", current.resolvedSfxGenre.name, current.sfxSeedHex)
            10 -> Triple("BNT", current.resolvedBentGenre.name, current.bentSeedHex)
            11 -> Triple("HYB", current.resolvedHybridGenre.name, current.hybridSeedHex)
            12 -> Triple("PRC", current.resolvedMembraneGenre.name, current.membraneSeedHex)
            13 -> Triple("BRS", current.resolvedBrassGenre.name, current.brassSeedHex)
            15 -> Triple("PLK", current.resolvedPluckGenre.name, current.pluckSeedHex)
            16 -> Triple("STB", current.resolvedClubStabGenre.name, current.clubStabSeedHex)
            17 -> Triple("AFR", current.resolvedAfricanPercGenre.name, current.africanPercSeedHex)
            18 -> Triple("ASI", current.resolvedAsianPercGenre.name, current.asianPercSeedHex)
            else -> Triple("VA", current.resolvedDrumGenre.name, current.drumSeedHex)
        }
        return KitShareCodec.encode(
            engineTag = tag,
            genreEnumName = genreName,
            rootNote = current.rootNote,
            scale = current.selectedScale,
            bpm = current.activeBpm,
            seedHex = seed,
            pads = current.activePads,
            shaping = buildShapingConfig(current, current.activeTab) ?: KitShapingConfig()
        )
    }

    fun saveActiveKitToVault(customName: String = "", rawTags: String = "") {
        val current = _state.value
        if (current.activeTab !in 0..18 || current.activePads.size != 16) return
        val (tag, genreShort, genreEnumName) = when (current.activeTab) {
            1 -> Triple("808", current.resolved808Genre.shortLabel, current.resolved808Genre.name)
            2 -> Triple("FM", current.resolvedFmGenre.shortLabel, current.resolvedFmGenre.name)
            3 -> Triple("MDL", current.resolvedModalGenre.shortLabel, current.resolvedModalGenre.name)
            4 -> Triple("CHP", current.resolvedChipGenre.shortLabel, current.resolvedChipGenre.name)
            5 -> Triple("ADD", current.resolvedAdditiveGenre.shortLabel, current.resolvedAdditiveGenre.name)
            6 -> Triple("CRD", current.resolvedChordGenre.shortLabel, current.resolvedChordGenre.name)
            7 -> Triple("LAT", current.resolvedPercGenre.shortLabel, current.resolvedPercGenre.name)
            9 -> Triple("SFX", current.resolvedSfxGenre.shortLabel, current.resolvedSfxGenre.name)
            10 -> Triple("BNT", current.resolvedBentGenre.shortLabel, current.resolvedBentGenre.name)
            11 -> Triple("HYB", current.resolvedHybridGenre.shortLabel, current.hybridHybridGenreSafe())
            12 -> Triple("PRC", current.resolvedMembraneGenre.shortLabel, current.resolvedMembraneGenre.name)
            13 -> Triple("BRS", current.resolvedBrassGenre.shortLabel, current.resolvedBrassGenre.name)
            15 -> Triple("PLK", current.resolvedPluckGenre.shortLabel, current.resolvedPluckGenre.name)
            16 -> Triple("STB", current.resolvedClubStabGenre.shortLabel, current.resolvedClubStabGenre.name)
            17 -> Triple("AFR", current.resolvedAfricanPercGenre.shortLabel, current.resolvedAfricanPercGenre.name)
            18 -> Triple("ASI", current.resolvedAsianPercGenre.shortLabel, current.resolvedAsianPercGenre.name)
            else -> Triple("VA", current.resolvedDrumGenre.shortLabel, current.resolvedDrumGenre.name)
        }
        val seed = when (current.activeTab) {
            1 -> current.sub808SeedHex
            2 -> current.fmSeedHex
            3 -> current.modalSeedHex
            4 -> current.chipSeedHex
            5 -> current.additiveSeedHex
            6 -> current.chordSeedHex
            7 -> current.percSeedHex
            9 -> current.sfxSeedHex
            10 -> current.bentSeedHex
            11 -> current.hybridSeedHex
            12 -> current.membraneSeedHex
            13 -> current.brassSeedHex
            15 -> current.pluckSeedHex
            16 -> current.clubStabSeedHex
            17 -> current.africanPercSeedHex
            18 -> current.asianPercSeedHex
            else -> current.drumSeedHex
        }
        val extraTags = rawTags.split(',', ' ').map { it.trim() }.filter { it.isNotEmpty() }
        viewModelScope.launch(Dispatchers.IO) {
            val shareCode = buildActiveKitShareCode(current)
            val saved = vaultStorage.saveKit(
                name = customName,
                engineTag = tag,
                genreShort = genreShort,
                genreEnumName = genreEnumName,
                seedHex = seed,
                rootNote = current.rootNote,
                scale = current.selectedScale,
                suggestedBpm = current.activeBpm,
                shareCode = shareCode,
                pads = current.activePads,
                tags = extraTags
            )
            val updatedList = vaultStorage.listKits()
            _state.update {
                it.copy(
                    savedKits = updatedList,
                    statusMessage = if (saved != null) "SAVED TO VAULT: ${saved.name.uppercase()}" else "ERR: VAULT SAVE FAILED"
                )
            }
        }
    }

    fun setVaultFilter(
        query: String = _state.value.vaultSearchQuery,
        favoritesOnly: Boolean = _state.value.vaultFavoritesOnly
    ) {
        _state.update { it.copy(vaultSearchQuery = query, vaultFavoritesOnly = favoritesOnly) }
    }

    fun toggleVaultFavorite(kitId: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val result = runCatching { vaultStorage.toggleFavorite(kitId) }
            val updated = result.getOrNull()
            val updatedList = vaultStorage.listKits()
            _state.update {
                it.copy(
                    savedKits = updatedList,
                    statusMessage = when {
                        result.isFailure -> "ERR: ${result.exceptionOrNull()?.message}"
                        updated?.isFavorite == true -> "STARRED: ${updated.name.uppercase()}"
                        else -> "UPDATED VAULT FAVORITE"
                    }
                )
            }
        }
    }

    fun updateVaultKitTags(kitId: String, rawTags: String) {
        val extra = rawTags.split(',', ' ').map { it.trim() }.filter { it.isNotEmpty() }
        viewModelScope.launch(Dispatchers.IO) {
            val result = runCatching { vaultStorage.updateKitTags(kitId, extra) }
            val updatedList = vaultStorage.listKits()
            _state.update { it.copy(savedKits = updatedList, statusMessage = if (result.isSuccess) "UPDATED VAULT TAGS" else "ERR: ${result.exceptionOrNull()?.message}") }
        }
    }

    fun loadKitFromVault(kit: SavedUserKit) {
        vaultLoadJob?.cancel()
        vaultLoadJob = viewModelScope.launch(Dispatchers.IO) {
            val loadedPads = vaultStorage.loadKitPads(kit)
            if (loadedPads == null || loadedPads.size != 16) {
                _state.update { it.copy(statusMessage = "ERR: CORRUPT VAULT KIT") }
                return@launch
            }
            val targetTab = when (kit.engineTag.uppercase(Locale.ROOT)) {
                "808" -> 1
                "FM" -> 2
                "MDL" -> 3
                "CHP" -> 4
                "ADD" -> 5
                "CRD" -> 6
                "LAT", "PER" -> 7
                "SFX" -> 9
                "BNT" -> 10
                "HYB" -> 11
                "PRC", "DRM" -> 12
                "BRS" -> 13
                "PLK" -> 15
                "STB" -> 16
                "AFR" -> 17
                "ASI" -> 18
                else -> 0
            }
            val snap = _state.value
            val decodedGenreName = kit.genreEnumName.ifEmpty {
                KitShareCodec.decode(kit.shareCode)?.genreName.orEmpty()
            }
            lastKitTab = targetTab
            when (targetTab) {
                1 -> {
                    sub808RollJob?.cancel()
                    val g = runCatching { Sub808Genre.valueOf(decodedGenreName) }.getOrElse { snap.resolved808Genre }
                    val (canPrev, canNext) = sub808History.push(kit.seedHex, g, loadedPads, kit.rootNote, kit.scale)
                    _state.update { it.copy(activeTab = 1, resolved808Genre = g, sub808SeedHex = kit.seedHex, sub808Pads = loadedPads, canPrev808Kit = canPrev, canNext808Kit = canNext, rootNote = kit.rootNote, selectedScale = kit.scale, grooveBpmOverride = kit.suggestedBpm, statusMessage = "LOADED 808: ${kit.name.uppercase()}") }
                }
                2 -> {
                    fmRollJob?.cancel()
                    val g = runCatching { FmDrumGenre.valueOf(decodedGenreName) }.getOrElse { snap.resolvedFmGenre }
                    val (canPrev, canNext) = fmHistory.push(kit.seedHex, g, loadedPads, kit.rootNote, kit.scale)
                    _state.update { it.copy(activeTab = 2, resolvedFmGenre = g, fmSeedHex = kit.seedHex, fmPads = loadedPads, canPrevFmKit = canPrev, canNextFmKit = canNext, rootNote = kit.rootNote, selectedScale = kit.scale, grooveBpmOverride = kit.suggestedBpm, statusMessage = "LOADED FM: ${kit.name.uppercase()}") }
                }
                3 -> {
                    modalRollJob?.cancel()
                    val g = runCatching { ModalDrumGenre.valueOf(decodedGenreName) }.getOrElse { snap.resolvedModalGenre }
                    val (canPrev, canNext) = modalHistory.push(kit.seedHex, g, loadedPads, kit.rootNote, kit.scale)
                    _state.update { it.copy(activeTab = 3, resolvedModalGenre = g, modalSeedHex = kit.seedHex, modalPads = loadedPads, canPrevModalKit = canPrev, canNextModalKit = canNext, rootNote = kit.rootNote, selectedScale = kit.scale, grooveBpmOverride = kit.suggestedBpm, statusMessage = "LOADED MDL: ${kit.name.uppercase()}") }
                }
                4 -> {
                    chipRollJob?.cancel()
                    val g = runCatching { ChipDrumGenre.valueOf(decodedGenreName) }.getOrElse { snap.resolvedChipGenre }
                    val (canPrev, canNext) = chipHistory.push(kit.seedHex, g, loadedPads, kit.rootNote, kit.scale)
                    _state.update { it.copy(activeTab = 4, resolvedChipGenre = g, chipSeedHex = kit.seedHex, chipPads = loadedPads, canPrevChipKit = canPrev, canNextChipKit = canNext, rootNote = kit.rootNote, selectedScale = kit.scale, grooveBpmOverride = kit.suggestedBpm, statusMessage = "LOADED CHP: ${kit.name.uppercase()}") }
                }
                5 -> {
                    additiveRollJob?.cancel()
                    val g = runCatching { AdditiveDrumGenre.valueOf(decodedGenreName) }.getOrElse { snap.resolvedAdditiveGenre }
                    val (canPrev, canNext) = additiveHistory.push(kit.seedHex, g, loadedPads, kit.rootNote, kit.scale)
                    _state.update { it.copy(activeTab = 5, resolvedAdditiveGenre = g, additiveSeedHex = kit.seedHex, additivePads = loadedPads, canPrevAdditiveKit = canPrev, canNextAdditiveKit = canNext, rootNote = kit.rootNote, selectedScale = kit.scale, grooveBpmOverride = kit.suggestedBpm, statusMessage = "LOADED ADD: ${kit.name.uppercase()}") }
                }
                6 -> {
                    chordRollJob?.cancel()
                    val g = runCatching { ChordStabGenre.valueOf(decodedGenreName) }.getOrElse { snap.resolvedChordGenre }
                    val (canPrev, canNext) = chordHistory.push(kit.seedHex, g, loadedPads, kit.rootNote, kit.scale)
                    _state.update { it.copy(activeTab = 6, resolvedChordGenre = g, chordSeedHex = kit.seedHex, chordPads = loadedPads, canPrevChordKit = canPrev, canNextChordKit = canNext, rootNote = kit.rootNote, selectedScale = kit.scale, grooveBpmOverride = kit.suggestedBpm, statusMessage = "LOADED CRD: ${kit.name.uppercase()}") }
                }
                7 -> {
                    percRollJob?.cancel()
                    val g = runCatching { HandPercGenre.valueOf(decodedGenreName) }.getOrElse { snap.resolvedPercGenre }
                    val (canPrev, canNext) = percHistory.push(kit.seedHex, g, loadedPads, kit.rootNote, kit.scale)
                    _state.update { it.copy(activeTab = 7, resolvedPercGenre = g, percSeedHex = kit.seedHex, percPads = loadedPads, canPrevPercKit = canPrev, canNextPercKit = canNext, rootNote = kit.rootNote, selectedScale = kit.scale, grooveBpmOverride = kit.suggestedBpm, statusMessage = "LOADED LAT: ${kit.name.uppercase()}") }
                }
                9 -> {
                    sfxRollJob?.cancel()
                    val g = runCatching { DubSirenGenre.valueOf(decodedGenreName) }.getOrElse { snap.resolvedSfxGenre }
                    val (canPrev, canNext) = sfxHistory.push(kit.seedHex, g, loadedPads, kit.rootNote, kit.scale)
                    _state.update { it.copy(activeTab = 9, resolvedSfxGenre = g, sfxSeedHex = kit.seedHex, sfxPads = loadedPads, canPrevSfxKit = canPrev, canNextSfxKit = canNext, rootNote = kit.rootNote, selectedScale = kit.scale, grooveBpmOverride = kit.suggestedBpm, statusMessage = "LOADED SFX: ${kit.name.uppercase()}") }
                }
                10 -> {
                    bentRollJob?.cancel()
                    val g = runCatching { CircuitBentGenre.valueOf(decodedGenreName) }.getOrElse { snap.resolvedBentGenre }
                    val (canPrev, canNext) = bentHistory.push(kit.seedHex, g, loadedPads, kit.rootNote, kit.scale)
                    _state.update { it.copy(activeTab = 10, resolvedBentGenre = g, bentSeedHex = kit.seedHex, bentPads = loadedPads, canPrevBentKit = canPrev, canNextBentKit = canNext, rootNote = kit.rootNote, selectedScale = kit.scale, grooveBpmOverride = kit.suggestedBpm, statusMessage = "LOADED BNT: ${kit.name.uppercase()}") }
                }
                11 -> {
                    hybridRollJob?.cancel()
                    val g = runCatching { HybridKitGenre.valueOf(decodedGenreName) }.getOrElse { snap.resolvedHybridGenre }
                    val (canPrev, canNext) = hybridHistory.push(kit.seedHex, g, loadedPads, kit.rootNote, kit.scale)
                    _state.update { it.copy(activeTab = 11, resolvedHybridGenre = g, hybridSeedHex = kit.seedHex, hybridPads = loadedPads, canPrevHybridKit = canPrev, canNextHybridKit = canNext, rootNote = kit.rootNote, selectedScale = kit.scale, grooveBpmOverride = kit.suggestedBpm, statusMessage = "LOADED HYB: ${kit.name.uppercase()}") }
                }
                12 -> {
                    membraneRollJob?.cancel()
                    val g = runCatching { MembraneDrumGenre.valueOf(decodedGenreName) }.getOrElse { snap.resolvedMembraneGenre }
                    val (canPrev, canNext) = membraneHistory.push(kit.seedHex, g, loadedPads, kit.rootNote, kit.scale)
                    _state.update { it.copy(activeTab = 12, resolvedMembraneGenre = g, membraneSeedHex = kit.seedHex, membranePads = loadedPads, canPrevMembraneKit = canPrev, canNextMembraneKit = canNext, rootNote = kit.rootNote, selectedScale = kit.scale, grooveBpmOverride = kit.suggestedBpm, statusMessage = "LOADED PRC: ${kit.name.uppercase()}") }
                }
                13 -> {
                    brassRollJob?.cancel()
                    val g = runCatching { BrassHornGenre.valueOf(decodedGenreName) }.getOrElse { snap.resolvedBrassGenre }
                    val (canPrev, canNext) = brassHistory.push(kit.seedHex, g, loadedPads, kit.rootNote, kit.scale)
                    _state.update { it.copy(activeTab = 13, resolvedBrassGenre = g, brassSeedHex = kit.seedHex, brassPads = loadedPads, canPrevBrassKit = canPrev, canNextBrassKit = canNext, rootNote = kit.rootNote, selectedScale = kit.scale, grooveBpmOverride = kit.suggestedBpm, statusMessage = "LOADED BRS: ${kit.name.uppercase()}") }
                }
                15 -> {
                    pluckRollJob?.cancel()
                    val g = runCatching { SuperPluckGenre.valueOf(decodedGenreName) }.getOrElse { snap.resolvedPluckGenre }
                    val (canPrev, canNext) = pluckHistory.push(kit.seedHex, g, loadedPads, kit.rootNote, kit.scale)
                    _state.update { it.copy(activeTab = 15, resolvedPluckGenre = g, pluckSeedHex = kit.seedHex, pluckPads = loadedPads, canPrevPluckKit = canPrev, canNextPluckKit = canNext, rootNote = kit.rootNote, selectedScale = kit.scale, grooveBpmOverride = kit.suggestedBpm, statusMessage = "LOADED PLK: ${kit.name.uppercase()}") }
                }
                16 -> {
                    clubStabRollJob?.cancel()
                    val g = runCatching { ClubStabGenre.valueOf(decodedGenreName) }.getOrElse { snap.resolvedClubStabGenre }
                    val (canPrev, canNext) = clubStabHistory.push(kit.seedHex, g, loadedPads, kit.rootNote, kit.scale)
                    _state.update { it.copy(activeTab = 16, resolvedClubStabGenre = g, clubStabSeedHex = kit.seedHex, clubStabPads = loadedPads, canPrevClubStabKit = canPrev, canNextClubStabKit = canNext, rootNote = kit.rootNote, selectedScale = kit.scale, grooveBpmOverride = kit.suggestedBpm, statusMessage = "LOADED STB: ${kit.name.uppercase()}") }
                }
                17 -> {
                    africanPercRollJob?.cancel()
                    val g = runCatching { AfricanPercGenre.valueOf(decodedGenreName) }.getOrElse { snap.resolvedAfricanPercGenre }
                    val (canPrev, canNext) = africanPercHistory.push(kit.seedHex, g, loadedPads, kit.rootNote, kit.scale)
                    _state.update { it.copy(activeTab = 17, resolvedAfricanPercGenre = g, africanPercSeedHex = kit.seedHex, africanPercPads = loadedPads, canPrevAfricanPercKit = canPrev, canNextAfricanPercKit = canNext, rootNote = kit.rootNote, selectedScale = kit.scale, grooveBpmOverride = kit.suggestedBpm, statusMessage = "LOADED AFR: ${kit.name.uppercase()}") }
                }
                18 -> {
                    asianPercRollJob?.cancel()
                    val g = runCatching { AsianPercGenre.valueOf(decodedGenreName) }.getOrElse { snap.resolvedAsianPercGenre }
                    val (canPrev, canNext) = asianPercHistory.push(kit.seedHex, g, loadedPads, kit.rootNote, kit.scale)
                    _state.update { it.copy(activeTab = 18, resolvedAsianPercGenre = g, asianPercSeedHex = kit.seedHex, asianPercPads = loadedPads, canPrevAsianPercKit = canPrev, canNextAsianPercKit = canNext, rootNote = kit.rootNote, selectedScale = kit.scale, grooveBpmOverride = kit.suggestedBpm, statusMessage = "LOADED ASI: ${kit.name.uppercase()}") }
                }
                else -> {
                    drumRollJob?.cancel()
                    val g = runCatching { KitFlavor.valueOf(decodedGenreName) }.getOrElse { snap.resolvedDrumGenre }
                    val (canPrev, canNext) = drumHistory.push(kit.seedHex, g, loadedPads, kit.rootNote, kit.scale)
                    _state.update { it.copy(activeTab = 0, resolvedDrumGenre = g, drumSeedHex = kit.seedHex, drumPads = loadedPads, canPrevDrumKit = canPrev, canNextDrumKit = canNext, rootNote = kit.rootNote, selectedScale = kit.scale, grooveBpmOverride = kit.suggestedBpm, statusMessage = "LOADED VA: ${kit.name.uppercase()}") }
                }
            }
            persistAsync()
        }
    }

    fun deleteKitFromVault(kitId: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val result = vaultStorage.deleteKit(kitId)
            val updatedList = vaultStorage.listKits()
            _state.update {
                it.copy(savedKits = updatedList, statusMessage = result.fold(
                    onSuccess = { "REMOVED KIT FROM VAULT" },
                    onFailure = { error -> "ERR: ${error.message ?: "VAULT DELETE FAILED"}" }
                ))
            }
        }
    }

    fun importKitShareCode(rawCode: String): Boolean {
        val decoded = KitShareCodec.decode(rawCode)
        if (decoded == null) {
            _state.update { it.copy(statusMessage = "ERR: INVALID SHARE CODE") }
            return false
        }
        val seedInt = decoded.seedHex.toIntOrNull(16) ?: 0x0404
        val seededRandom = Random(seedInt)
        val current = _state.value
        val shaping = decoded.shaping ?: KitShapingConfig(current.dynamicsMode, current.tailLimitMode, seedInt, current.masterColorMode)
        val targetTab = when (decoded.engineTag) {
            "808" -> 1
            "FM" -> 2
            "MDL" -> 3
            "CHP" -> 4
            "ADD" -> 5
            "CRD" -> 6
            "LAT", "PER" -> 7
            "SFX" -> 9
            "BNT" -> 10
            "HYB" -> 11
            "PRC", "DRM" -> 12
            "BRS" -> 13
            "PLK" -> 15
            "STB" -> 16
            "AFR" -> 17
            "ASI" -> 18
            else -> 0
        }

        when (targetTab) {
            1 -> sub808RollJob?.cancel()
            2 -> fmRollJob?.cancel()
            3 -> modalRollJob?.cancel()
            4 -> chipRollJob?.cancel()
            5 -> additiveRollJob?.cancel()
            6 -> chordRollJob?.cancel()
            7 -> percRollJob?.cancel()
            9 -> sfxRollJob?.cancel()
            10 -> bentRollJob?.cancel()
            11 -> hybridRollJob?.cancel()
            12 -> membraneRollJob?.cancel()
            13 -> brassRollJob?.cancel()
            15 -> pluckRollJob?.cancel()
            16 -> clubStabRollJob?.cancel()
            17 -> africanPercRollJob?.cancel()
            18 -> asianPercRollJob?.cancel()
            else -> drumRollJob?.cancel()
        }
        shareImportJob?.cancel()
        shareImportJob = viewModelScope.launch(Dispatchers.Default) {
            lastKitTab = targetTab
            when (targetTab) {
                1 -> {
                    val g = runCatching { Sub808Genre.valueOf(decoded.genreName) }.getOrElse { Sub808Genre.ANY }
                    val resG = Sub808Synth.resolveGenre(g, seededRandom)
                    val rawPads = Sub808KitGenerator.generateRandom808Kit(resG, decoded.rootNote, decoded.scale, seededRandom)
                    val shaped = KitShaper.shapeKit(rawPads, shaping.dynamics, shaping.tailLimit, seedInt, shaping.masterColor)
                    val slots = shaped.mapIndexed { i, p -> PadSlotUi(i, p, isLocked = ((decoded.lockMask shr i) and 1) == 1) }
                    val (canPrev, canNext) = sub808History.push(decoded.seedHex, resG, slots, decoded.rootNote, decoded.scale)
                    _state.update { it.copy(activeTab = 1, selected808Genre = g, resolved808Genre = resG, sub808SeedHex = decoded.seedHex, sub808Pads = slots, canPrev808Kit = canPrev, canNext808Kit = canNext, rootNote = decoded.rootNote, selectedScale = decoded.scale, dynamicsMode = shaping.dynamics, tailLimitMode = shaping.tailLimit, masterColorMode = shaping.masterColor, grooveBpmOverride = decoded.bpm, statusMessage = "IMPORTED 808: ${resG.shortLabel.uppercase()} #${decoded.seedHex}") }
                }
                2 -> {
                    val g = runCatching { FmDrumGenre.valueOf(decoded.genreName) }.getOrElse { FmDrumGenre.ANY }
                    val resG = FmDrumSynth.resolveGenre(g, seededRandom)
                    val rawPads = FmDrumSynth.generateRandomFmKit(resG, decoded.rootNote, decoded.scale, seededRandom)
                    val shaped = KitShaper.shapeKit(rawPads, shaping.dynamics, shaping.tailLimit, seedInt, shaping.masterColor)
                    val slots = shaped.mapIndexed { i, p -> PadSlotUi(i, p, isLocked = ((decoded.lockMask shr i) and 1) == 1) }
                    val (canPrev, canNext) = fmHistory.push(decoded.seedHex, resG, slots, decoded.rootNote, decoded.scale)
                    _state.update { it.copy(activeTab = 2, selectedFmGenre = g, resolvedFmGenre = resG, fmSeedHex = decoded.seedHex, fmPads = slots, canPrevFmKit = canPrev, canNextFmKit = canNext, rootNote = decoded.rootNote, selectedScale = decoded.scale, dynamicsMode = shaping.dynamics, tailLimitMode = shaping.tailLimit, masterColorMode = shaping.masterColor, grooveBpmOverride = decoded.bpm, statusMessage = "IMPORTED FM: ${resG.shortLabel.uppercase()} #${decoded.seedHex}") }
                }
                3 -> {
                    val g = runCatching { ModalDrumGenre.valueOf(decoded.genreName) }.getOrElse { ModalDrumGenre.ANY }
                    val resG = ModalDrumSynth.resolveGenre(g, seededRandom)
                    val rawPads = ModalDrumSynth.generateRandomModalKit(resG, decoded.rootNote, decoded.scale, seededRandom)
                    val shaped = KitShaper.shapeKit(rawPads, shaping.dynamics, shaping.tailLimit, seedInt, shaping.masterColor)
                    val slots = shaped.mapIndexed { i, p -> PadSlotUi(i, p, isLocked = ((decoded.lockMask shr i) and 1) == 1) }
                    val (canPrev, canNext) = modalHistory.push(decoded.seedHex, resG, slots, decoded.rootNote, decoded.scale)
                    _state.update { it.copy(activeTab = 3, selectedModalGenre = g, resolvedModalGenre = resG, modalSeedHex = decoded.seedHex, modalPads = slots, canPrevModalKit = canPrev, canNextModalKit = canNext, rootNote = decoded.rootNote, selectedScale = decoded.scale, dynamicsMode = shaping.dynamics, tailLimitMode = shaping.tailLimit, masterColorMode = shaping.masterColor, grooveBpmOverride = decoded.bpm, statusMessage = "IMPORTED MDL: ${resG.shortLabel.uppercase()} #${decoded.seedHex}") }
                }
                4 -> {
                    val g = runCatching { ChipDrumGenre.valueOf(decoded.genreName) }.getOrElse { ChipDrumGenre.ANY }
                    val resG = ChipDrumSynth.resolveGenre(g, seededRandom)
                    val rawPads = ChipDrumSynth.generateRandomChipKit(resG, decoded.rootNote, decoded.scale, seededRandom)
                    val shaped = KitShaper.shapeKit(rawPads, shaping.dynamics, shaping.tailLimit, seedInt, shaping.masterColor)
                    val slots = shaped.mapIndexed { i, p -> PadSlotUi(i, p, isLocked = ((decoded.lockMask shr i) and 1) == 1) }
                    val (canPrev, canNext) = chipHistory.push(decoded.seedHex, resG, slots, decoded.rootNote, decoded.scale)
                    _state.update { it.copy(activeTab = 4, selectedChipGenre = g, resolvedChipGenre = resG, chipSeedHex = decoded.seedHex, chipPads = slots, canPrevChipKit = canPrev, canNextChipKit = canNext, rootNote = decoded.rootNote, selectedScale = decoded.scale, dynamicsMode = shaping.dynamics, tailLimitMode = shaping.tailLimit, masterColorMode = shaping.masterColor, grooveBpmOverride = decoded.bpm, statusMessage = "IMPORTED CHP: ${resG.shortLabel.uppercase()} #${decoded.seedHex}") }
                }
                5 -> {
                    val g = runCatching { AdditiveDrumGenre.valueOf(decoded.genreName) }.getOrElse { AdditiveDrumGenre.ANY }
                    val resG = AdditiveDrumSynth.resolveGenre(g, seededRandom)
                    val rawPads = AdditiveDrumSynth.generateRandomAdditiveKit(resG, decoded.rootNote, decoded.scale, seededRandom)
                    val shaped = KitShaper.shapeKit(rawPads, shaping.dynamics, shaping.tailLimit, seedInt, shaping.masterColor)
                    val slots = shaped.mapIndexed { i, p -> PadSlotUi(i, p, isLocked = ((decoded.lockMask shr i) and 1) == 1) }
                    val (canPrev, canNext) = additiveHistory.push(decoded.seedHex, resG, slots, decoded.rootNote, decoded.scale)
                    _state.update { it.copy(activeTab = 5, selectedAdditiveGenre = g, resolvedAdditiveGenre = resG, additiveSeedHex = decoded.seedHex, additivePads = slots, canPrevAdditiveKit = canPrev, canNextAdditiveKit = canNext, rootNote = decoded.rootNote, selectedScale = decoded.scale, dynamicsMode = shaping.dynamics, tailLimitMode = shaping.tailLimit, masterColorMode = shaping.masterColor, grooveBpmOverride = decoded.bpm, statusMessage = "IMPORTED ADD: ${resG.shortLabel.uppercase()} #${decoded.seedHex}") }
                }
                6 -> {
                    val g = runCatching { ChordStabGenre.valueOf(decoded.genreName) }.getOrElse { ChordStabGenre.ANY }
                    val resG = ChordStabSynth.resolveGenre(g, seededRandom)
                    val rawPads = ChordStabSynth.generateRandomChordKit(resG, decoded.rootNote, decoded.scale, seededRandom)
                    val shaped = KitShaper.shapeKit(rawPads, shaping.dynamics, shaping.tailLimit, seedInt, shaping.masterColor)
                    val slots = shaped.mapIndexed { i, p -> PadSlotUi(i, p, isLocked = ((decoded.lockMask shr i) and 1) == 1) }
                    val (canPrev, canNext) = chordHistory.push(decoded.seedHex, resG, slots, decoded.rootNote, decoded.scale)
                    _state.update { it.copy(activeTab = 6, selectedChordGenre = g, resolvedChordGenre = resG, chordSeedHex = decoded.seedHex, chordPads = slots, canPrevChordKit = canPrev, canNextChordKit = canNext, rootNote = decoded.rootNote, selectedScale = decoded.scale, dynamicsMode = shaping.dynamics, tailLimitMode = shaping.tailLimit, masterColorMode = shaping.masterColor, grooveBpmOverride = decoded.bpm, statusMessage = "IMPORTED CRD: ${resG.shortLabel.uppercase()} #${decoded.seedHex}") }
                }
                7 -> {
                    val g = runCatching { HandPercGenre.valueOf(decoded.genreName) }.getOrElse { HandPercGenre.ANY }
                    val resG = HandPercSynth.resolveGenre(g, seededRandom)
                    val rawPads = HandPercSynth.generateRandomPercKit(resG, decoded.rootNote, decoded.scale, seededRandom)
                    val shaped = KitShaper.shapeKit(rawPads, shaping.dynamics, shaping.tailLimit, seedInt, shaping.masterColor)
                    val slots = shaped.mapIndexed { i, p -> PadSlotUi(i, p, isLocked = ((decoded.lockMask shr i) and 1) == 1) }
                    val (canPrev, canNext) = percHistory.push(decoded.seedHex, resG, slots, decoded.rootNote, decoded.scale)
                    _state.update { it.copy(activeTab = 7, selectedPercGenre = g, resolvedPercGenre = resG, percSeedHex = decoded.seedHex, percPads = slots, canPrevPercKit = canPrev, canNextPercKit = canNext, rootNote = decoded.rootNote, selectedScale = decoded.scale, dynamicsMode = shaping.dynamics, tailLimitMode = shaping.tailLimit, masterColorMode = shaping.masterColor, grooveBpmOverride = decoded.bpm, statusMessage = "IMPORTED LAT: ${resG.shortLabel.uppercase()} #${decoded.seedHex}") }
                }
                9 -> {
                    val g = runCatching { DubSirenGenre.valueOf(decoded.genreName) }.getOrElse { DubSirenGenre.ANY }
                    val resG = DubSirenSynth.resolveGenre(g, seededRandom)
                    val rawPads = DubSirenSynth.generateRandomSfxKit(resG, decoded.rootNote, decoded.scale, seededRandom)
                    val shaped = KitShaper.shapeKit(rawPads, shaping.dynamics, shaping.tailLimit, seedInt, shaping.masterColor)
                    val slots = shaped.mapIndexed { i, p -> PadSlotUi(i, p, isLocked = ((decoded.lockMask shr i) and 1) == 1) }
                    val (canPrev, canNext) = sfxHistory.push(decoded.seedHex, resG, slots, decoded.rootNote, decoded.scale)
                    _state.update { it.copy(activeTab = 9, selectedSfxGenre = g, resolvedSfxGenre = resG, sfxSeedHex = decoded.seedHex, sfxPads = slots, canPrevSfxKit = canPrev, canNextSfxKit = canNext, rootNote = decoded.rootNote, selectedScale = decoded.scale, dynamicsMode = shaping.dynamics, tailLimitMode = shaping.tailLimit, masterColorMode = shaping.masterColor, grooveBpmOverride = decoded.bpm, statusMessage = "IMPORTED SFX: ${resG.shortLabel.uppercase()} #${decoded.seedHex}") }
                }
                10 -> {
                    val g = runCatching { CircuitBentGenre.valueOf(decoded.genreName) }.getOrElse { CircuitBentGenre.ANY }
                    val resG = CircuitBentSynth.resolveGenre(g, seededRandom)
                    val rawPads = CircuitBentSynth.generateRandomBentKit(resG, decoded.rootNote, decoded.scale, seededRandom)
                    val shaped = KitShaper.shapeKit(rawPads, shaping.dynamics, shaping.tailLimit, seedInt, shaping.masterColor)
                    val slots = shaped.mapIndexed { i, p -> PadSlotUi(i, p, isLocked = ((decoded.lockMask shr i) and 1) == 1) }
                    val (canPrev, canNext) = bentHistory.push(decoded.seedHex, resG, slots, decoded.rootNote, decoded.scale)
                    _state.update { it.copy(activeTab = 10, selectedBentGenre = g, resolvedBentGenre = resG, bentSeedHex = decoded.seedHex, bentPads = slots, canPrevBentKit = canPrev, canNextBentKit = canNext, rootNote = decoded.rootNote, selectedScale = decoded.scale, dynamicsMode = shaping.dynamics, tailLimitMode = shaping.tailLimit, masterColorMode = shaping.masterColor, grooveBpmOverride = decoded.bpm, statusMessage = "IMPORTED BNT: ${resG.shortLabel.uppercase()} #${decoded.seedHex}") }
                }
                11 -> {
                    val g = runCatching { HybridKitGenre.valueOf(decoded.genreName) }.getOrElse { HybridKitGenre.ANY }
                    val resG = HybridKitGenerator.resolveGenre(g, seededRandom)
                    val rawPads = HybridKitGenerator.generateRandomHybridKit(resG, decoded.rootNote, decoded.scale, seededRandom)
                    val shaped = KitShaper.shapeKit(rawPads, shaping.dynamics, shaping.tailLimit, seedInt, shaping.masterColor)
                    val slots = shaped.mapIndexed { i, p -> PadSlotUi(i, p, isLocked = ((decoded.lockMask shr i) and 1) == 1) }
                    val (canPrev, canNext) = hybridHistory.push(decoded.seedHex, resG, slots, decoded.rootNote, decoded.scale)
                    _state.update { it.copy(activeTab = 11, selectedHybridGenre = g, resolvedHybridGenre = resG, hybridSeedHex = decoded.seedHex, hybridPads = slots, canPrevHybridKit = canPrev, canNextHybridKit = canNext, rootNote = decoded.rootNote, selectedScale = decoded.scale, dynamicsMode = shaping.dynamics, tailLimitMode = shaping.tailLimit, masterColorMode = shaping.masterColor, grooveBpmOverride = decoded.bpm, statusMessage = "IMPORTED HYB: ${resG.shortLabel.uppercase()} #${decoded.seedHex}") }
                }
                12 -> {
                    val g = runCatching { MembraneDrumGenre.valueOf(decoded.genreName) }.getOrElse { MembraneDrumGenre.ANY }
                    val resG = MembraneDrumSynth.resolveGenre(g, seededRandom)
                    val rawPads = MembraneDrumSynth.generateRandomMembraneKit(resG, decoded.rootNote, decoded.scale, seededRandom)
                    val shaped = KitShaper.shapeKit(rawPads, shaping.dynamics, shaping.tailLimit, seedInt, shaping.masterColor)
                    val slots = shaped.mapIndexed { i, p -> PadSlotUi(i, p, isLocked = ((decoded.lockMask shr i) and 1) == 1) }
                    val (canPrev, canNext) = membraneHistory.push(decoded.seedHex, resG, slots, decoded.rootNote, decoded.scale)
                    _state.update { it.copy(activeTab = 12, selectedMembraneGenre = g, resolvedMembraneGenre = resG, membraneSeedHex = decoded.seedHex, membranePads = slots, canPrevMembraneKit = canPrev, canNextMembraneKit = canNext, rootNote = decoded.rootNote, selectedScale = decoded.scale, dynamicsMode = shaping.dynamics, tailLimitMode = shaping.tailLimit, masterColorMode = shaping.masterColor, grooveBpmOverride = decoded.bpm, statusMessage = "IMPORTED PRC: ${resG.shortLabel.uppercase()} #${decoded.seedHex}") }
                }
                13 -> {
                    val g = runCatching { BrassHornGenre.valueOf(decoded.genreName) }.getOrElse { BrassHornGenre.ANY }
                    val resG = BrassHornSynth.resolveGenre(g, seededRandom)
                    val rawPads = BrassHornSynth.generateRandomBrassKit(resG, decoded.rootNote, decoded.scale, seededRandom)
                    val shaped = KitShaper.shapeKit(rawPads, shaping.dynamics, shaping.tailLimit, seedInt, shaping.masterColor)
                    val slots = shaped.mapIndexed { i, p -> PadSlotUi(i, p, isLocked = ((decoded.lockMask shr i) and 1) == 1) }
                    val (canPrev, canNext) = brassHistory.push(decoded.seedHex, resG, slots, decoded.rootNote, decoded.scale)
                    _state.update { it.copy(activeTab = 13, selectedBrassGenre = g, resolvedBrassGenre = resG, brassSeedHex = decoded.seedHex, brassPads = slots, canPrevBrassKit = canPrev, canNextBrassKit = canNext, rootNote = decoded.rootNote, selectedScale = decoded.scale, dynamicsMode = shaping.dynamics, tailLimitMode = shaping.tailLimit, masterColorMode = shaping.masterColor, grooveBpmOverride = decoded.bpm, statusMessage = "IMPORTED BRS: ${resG.shortLabel.uppercase()} #${decoded.seedHex}") }
                }
                15 -> {
                    val g = runCatching { SuperPluckGenre.valueOf(decoded.genreName) }.getOrElse { SuperPluckGenre.ANY }
                    val resG = SuperPluckSynth.resolveGenre(g, seededRandom)
                    val rawPads = SuperPluckSynth.generateRandomPluckKit(resG, decoded.rootNote, decoded.scale, seededRandom)
                    val shaped = KitShaper.shapeKit(rawPads, shaping.dynamics, shaping.tailLimit, seedInt, shaping.masterColor)
                    val slots = shaped.mapIndexed { i, p -> PadSlotUi(i, p, isLocked = ((decoded.lockMask shr i) and 1) == 1) }
                    val (canPrev, canNext) = pluckHistory.push(decoded.seedHex, resG, slots, decoded.rootNote, decoded.scale)
                    _state.update { it.copy(activeTab = 15, selectedPluckGenre = g, resolvedPluckGenre = resG, pluckSeedHex = decoded.seedHex, pluckPads = slots, canPrevPluckKit = canPrev, canNextPluckKit = canNext, rootNote = decoded.rootNote, selectedScale = decoded.scale, dynamicsMode = shaping.dynamics, tailLimitMode = shaping.tailLimit, masterColorMode = shaping.masterColor, grooveBpmOverride = decoded.bpm, statusMessage = "IMPORTED PLK: ${resG.shortLabel.uppercase()} #${decoded.seedHex}") }
                }
                16 -> {
                    val g = runCatching { ClubStabGenre.valueOf(decoded.genreName) }.getOrElse { ClubStabGenre.ANY }
                    val resG = ClubStabSynth.resolveGenre(g, seededRandom)
                    val rawPads = ClubStabSynth.generateRandomClubStabKit(resG, decoded.rootNote, decoded.scale, seededRandom)
                    val shaped = KitShaper.shapeKit(rawPads, shaping.dynamics, shaping.tailLimit, seedInt, shaping.masterColor)
                    val slots = shaped.mapIndexed { i, p -> PadSlotUi(i, p, isLocked = ((decoded.lockMask shr i) and 1) == 1) }
                    val (canPrev, canNext) = clubStabHistory.push(decoded.seedHex, resG, slots, decoded.rootNote, decoded.scale)
                    _state.update { it.copy(activeTab = 16, selectedClubStabGenre = g, resolvedClubStabGenre = resG, clubStabSeedHex = decoded.seedHex, clubStabPads = slots, canPrevClubStabKit = canPrev, canNextClubStabKit = canNext, rootNote = decoded.rootNote, selectedScale = decoded.scale, dynamicsMode = shaping.dynamics, tailLimitMode = shaping.tailLimit, masterColorMode = shaping.masterColor, grooveBpmOverride = decoded.bpm, statusMessage = "IMPORTED STB: ${resG.shortLabel.uppercase()} #${decoded.seedHex}") }
                }
                17 -> {
                    val g = runCatching { AfricanPercGenre.valueOf(decoded.genreName) }.getOrElse { AfricanPercGenre.ANY }
                    val resG = AfricanPercSynth.resolveGenre(g, seededRandom)
                    val rawPads = AfricanPercSynth.generateRandomAfricanPercKit(resG, decoded.rootNote, decoded.scale, seededRandom)
                    val shaped = KitShaper.shapeKit(rawPads, shaping.dynamics, shaping.tailLimit, seedInt, shaping.masterColor)
                    val slots = shaped.mapIndexed { i, p -> PadSlotUi(i, p, isLocked = ((decoded.lockMask shr i) and 1) == 1) }
                    val (canPrev, canNext) = africanPercHistory.push(decoded.seedHex, resG, slots, decoded.rootNote, decoded.scale)
                    _state.update { it.copy(activeTab = 17, selectedAfricanPercGenre = g, resolvedAfricanPercGenre = resG, africanPercSeedHex = decoded.seedHex, africanPercPads = slots, canPrevAfricanPercKit = canPrev, canNextAfricanPercKit = canNext, rootNote = decoded.rootNote, selectedScale = decoded.scale, dynamicsMode = shaping.dynamics, tailLimitMode = shaping.tailLimit, masterColorMode = shaping.masterColor, grooveBpmOverride = decoded.bpm, statusMessage = "IMPORTED AFR: ${resG.shortLabel.uppercase()} #${decoded.seedHex}") }
                }
                18 -> {
                    val g = runCatching { AsianPercGenre.valueOf(decoded.genreName) }.getOrElse { AsianPercGenre.ANY }
                    val resG = AsianPercSynth.resolveGenre(g, seededRandom)
                    val rawPads = AsianPercSynth.generateRandomAsianPercKit(resG, decoded.rootNote, decoded.scale, seededRandom)
                    val shaped = KitShaper.shapeKit(rawPads, shaping.dynamics, shaping.tailLimit, seedInt, shaping.masterColor)
                    val slots = shaped.mapIndexed { i, p -> PadSlotUi(i, p, isLocked = ((decoded.lockMask shr i) and 1) == 1) }
                    val (canPrev, canNext) = asianPercHistory.push(decoded.seedHex, resG, slots, decoded.rootNote, decoded.scale)
                    _state.update { it.copy(activeTab = 18, selectedAsianPercGenre = g, resolvedAsianPercGenre = resG, asianPercSeedHex = decoded.seedHex, asianPercPads = slots, canPrevAsianPercKit = canPrev, canNextAsianPercKit = canNext, rootNote = decoded.rootNote, selectedScale = decoded.scale, dynamicsMode = shaping.dynamics, tailLimitMode = shaping.tailLimit, masterColorMode = shaping.masterColor, grooveBpmOverride = decoded.bpm, statusMessage = "IMPORTED ASI: ${resG.shortLabel.uppercase()} #${decoded.seedHex}") }
                }
                else -> {
                    val g = runCatching { KitFlavor.valueOf(decoded.genreName) }.getOrElse { KitFlavor.RANDOM }
                    val resG = KitGenerator.resolveFlavor(g, seededRandom)
                    val rawPads = KitGenerator.generateRandomKit(resG, decoded.rootNote, decoded.scale, seededRandom)
                    val shaped = KitShaper.shapeKit(rawPads, shaping.dynamics, shaping.tailLimit, seedInt, shaping.masterColor)
                    val slots = shaped.mapIndexed { i, p -> PadSlotUi(i, p, isLocked = ((decoded.lockMask shr i) and 1) == 1) }
                    val (canPrev, canNext) = drumHistory.push(decoded.seedHex, resG, slots, decoded.rootNote, decoded.scale)
                    _state.update { it.copy(activeTab = 0, selectedDrumGenre = g, resolvedDrumGenre = resG, drumSeedHex = decoded.seedHex, drumPads = slots, canPrevDrumKit = canPrev, canNextDrumKit = canNext, rootNote = decoded.rootNote, selectedScale = decoded.scale, dynamicsMode = shaping.dynamics, tailLimitMode = shaping.tailLimit, masterColorMode = shaping.masterColor, grooveBpmOverride = decoded.bpm, statusMessage = "IMPORTED VA: ${resG.shortLabel.uppercase()} #${decoded.seedHex}") }
                }
            }
            persistAsync()
        }
        return true
    }

    // === MULTI-BANK BATCH QUEUE ===

    private fun resolveExportTab(current: GeneratorUiState): Int =
        if (current.activeTab == 20) 20 else (current.activeTab.takeIf { it in 0..18 } ?: lastKitTab)

    private fun buildShapingConfig(st: GeneratorUiState, tab: Int): KitShapingConfig? {
        if (tab == 20) return null
        val seedHex = when (tab) {
            1 -> st.sub808SeedHex
            2 -> st.fmSeedHex
            3 -> st.modalSeedHex
            4 -> st.chipSeedHex
            5 -> st.additiveSeedHex
            6 -> st.chordSeedHex
            7 -> st.percSeedHex
            9 -> st.sfxSeedHex
            10 -> st.bentSeedHex
            11 -> st.hybridSeedHex
            12 -> st.membraneSeedHex
            13 -> st.brassSeedHex
            15 -> st.pluckSeedHex
            16 -> st.clubStabSeedHex
            17 -> st.africanPercSeedHex
            18 -> st.asianPercSeedHex
            else -> st.drumSeedHex
        }
        return KitShapingConfig(
            dynamics = st.dynamicsMode,
            tailLimit = st.tailLimitMode,
            seed = seedHex.toIntOrNull(16) ?: 404,
            masterColor = st.masterColorMode
        )
    }

    fun queueActiveKitToBank(bankChar: Char) {
        val current = _state.value
        val tab = current.activeTab
        if (!isPadGridTab(tab) || current.activePads.size != 16) return
        if (tab == 20 && current.activePads.none { !it.isEmptyCollectorSlot() }) {
            _state.update { it.copy(statusMessage = "[PADS] BANK ${current.activeCollectorBankIndex + 1} IS EMPTY") }
            return
        }
        val (tag, genreLabel, seed) = when (tab) {
            1 -> Triple("808", current.resolved808Genre.shortLabel, current.sub808SeedHex)
            2 -> Triple("FM", current.resolvedFmGenre.shortLabel, current.fmSeedHex)
            3 -> Triple("MDL", current.resolvedModalGenre.shortLabel, current.modalSeedHex)
            4 -> Triple("CHP", current.resolvedChipGenre.shortLabel, current.chipSeedHex)
            5 -> Triple("ADD", current.resolvedAdditiveGenre.shortLabel, current.additiveSeedHex)
            6 -> Triple("CRD", current.resolvedChordGenre.shortLabel, current.chordSeedHex)
            7 -> Triple("LAT", current.resolvedPercGenre.shortLabel, current.percSeedHex)
            9 -> Triple("SFX", current.resolvedSfxGenre.shortLabel, current.sfxSeedHex)
            10 -> Triple("BNT", current.resolvedBentGenre.shortLabel, current.bentSeedHex)
            11 -> Triple("HYB", current.resolvedHybridGenre.shortLabel, current.hybridSeedHex)
            12 -> Triple("PRC", current.resolvedMembraneGenre.shortLabel, current.membraneSeedHex)
            13 -> Triple("BRS", current.resolvedBrassGenre.shortLabel, current.brassSeedHex)
            15 -> Triple("PLK", current.resolvedPluckGenre.shortLabel, current.pluckSeedHex)
            16 -> Triple("STB", current.resolvedClubStabGenre.shortLabel, current.clubStabSeedHex)
            17 -> Triple("AFR", current.resolvedAfricanPercGenre.shortLabel, current.africanPercSeedHex)
            18 -> Triple("ASI", current.resolvedAsianPercGenre.shortLabel, current.asianPercSeedHex)
            20 -> Triple(
                "PAD",
                "BANK ${current.activeCollectorBankIndex + 1}",
                "%02dP".format(Locale.ROOT, current.activePads.count { !it.isEmptyCollectorSlot() })
            )
            else -> Triple("VA", current.resolvedDrumGenre.shortLabel, current.drumSeedHex)
        }
        val entry = BatchBankEntry(
            bankChar = bankChar,
            engineTag = tag,
            genreLabel = genreLabel,
            seedHex = seed,
            suggestedBpm = current.activeBpm,
            is808Kit = (tab == 1),
            pads = current.activePads.map {
                it.kitPad.copy(pcm = it.kitPad.pcm.copyOf(), stereoPcm = it.kitPad.stereoPcm?.copyOf())
            },
            sourceCollectorBankIndex = if (tab == 20) current.activeCollectorBankIndex else null,
            shapingConfig = buildShapingConfig(current, tab),
            groovePattern = resolveActiveGroovePattern(current)
        )
        _state.update {
            val nextQueue = (it.batchQueue + (bankChar to entry)).toSortedMap()
            it.copy(
                batchQueue = nextQueue,
                statusMessage = "QUEUED BANK $bankChar: [$tag] ${genreLabel.uppercase()} (${nextQueue.size} BANKS)"
            )
        }
    }

    fun autoBuildMixtapeBatch(template: MixtapeTemplate) {
        val current = _state.value
        if (mixtapeBuildJob?.isActive == true || current.isExporting) return
        val bpm = current.grooveBpmOverride ?: template.defaultBpm
        val rootNote = current.rootNote
        val scale = current.selectedScale
        val dyn = current.dynamicsMode
        val tail = current.tailLimitMode
        val color = current.masterColorMode

        data class MixSlot(
            val bank: Char,
            val tag: String,
            val genreLabel: String,
            val is808: Boolean,
            val render: (kotlin.random.Random, Int, MusicalScale) -> List<KitPad>
        )

        val slots: List<MixSlot> = when (template) {
            MixtapeTemplate.TRAP_DRILL -> listOf(
                MixSlot('A', "VA", "Trap/Drill", false) { r, rn, sc -> KitGenerator.generateRandomKit(KitFlavor.TRAP_DRILL, rn, sc, r) },
                MixSlot('B', "808", "Trap 808", true) { r, rn, sc -> Sub808KitGenerator.generateRandom808Kit(Sub808Genre.TRAP_DRILL, rn, sc, r) },
                MixSlot('C', "CRD", "Dark Trap", false) { r, rn, sc -> ChordStabSynth.generateRandomChordKit(ChordStabGenre.TRAP_DARK_PAD, rn, sc, r) },
                MixSlot('D', "BRS", "Drill Brass", false) { r, rn, sc -> BrassHornSynth.generateRandomBrassKit(BrassHornGenre.DRILL_DARK_BRASS, rn, sc, r) }
            )
            MixtapeTemplate.BOOMBAP_LOFI -> listOf(
                MixSlot('A', "VA", "Boom-Bap", false) { r, rn, sc -> KitGenerator.generateRandomKit(KitFlavor.BOOM_BAP, rn, sc, r) },
                MixSlot('B', "808", "Boom-Bap 808", true) { r, rn, sc -> Sub808KitGenerator.generateRandom808Kit(Sub808Genre.BOOM_BAP, rn, sc, r) },
                MixSlot('C', "CRD", "LoFi Jazz", false) { r, rn, sc -> ChordStabSynth.generateRandomChordKit(ChordStabGenre.LOFI_JAZZ_SP, rn, sc, r) },
                MixSlot('D', "SFX", "Space Echo", false) { r, rn, sc -> DubSirenSynth.generateRandomSfxKit(DubSirenGenre.SPACE_ECHO_SFX, rn, sc, r) }
            )
            MixtapeTemplate.AFRO_AMAPIANO -> listOf(
                MixSlot('A', "AFR", "Afrobeat", false) { r, rn, sc -> AfricanPercSynth.generateRandomAfricanPercKit(AfricanPercGenre.AFROBEAT_LAGOS, rn, sc, r) },
                MixSlot('B', "808", "Amapiano Log", true) { r, rn, sc -> Sub808KitGenerator.generateRandom808Kit(Sub808Genre.AMAPIANO_LOG, rn, sc, r) },
                MixSlot('C', "MDL", "Amapiano Mdl", false) { r, rn, sc -> ModalDrumSynth.generateRandomModalKit(ModalDrumGenre.AMAPIANO_LOG, rn, sc, r) },
                MixSlot('D', "CRD", "Neo-Soul Keys", false) { r, rn, sc -> ChordStabSynth.generateRandomChordKit(ChordStabGenre.NEO_SOUL_CHORD, rn, sc, r) }
            )
            MixtapeTemplate.CLUB_RAVE -> listOf(
                MixSlot('A', "VA", "House 909", false) { r, rn, sc -> KitGenerator.generateRandomKit(KitFlavor.HOUSE_909, rn, sc, r) },
                MixSlot('B', "STB", "90s M1 Stab", false) { r, rn, sc -> ClubStabSynth.generateRandomClubStabKit(ClubStabGenre.HOUSE_90S_M1, rn, sc, r) },
                MixSlot('C', "FM", "Club FM", false) { r, rn, sc -> FmDrumSynth.generateRandomFmKit(FmDrumGenre.DIGITONE_CLUB, rn, sc, r) },
                MixSlot('D', "PLK", "Prog Pluck", false) { r, rn, sc -> SuperPluckSynth.generateRandomPluckKit(SuperPluckGenre.PROG_HOUSE_PLK, rn, sc, r) }
            )
            MixtapeTemplate.DUB_SOUNDSYSTEM -> listOf(
                MixSlot('A', "VA", "Dub Reggae", false) { r, rn, sc -> KitGenerator.generateRandomKit(KitFlavor.DUB_REGGAE, rn, sc, r) },
                MixSlot('B', "808", "Dub Sub", true) { r, rn, sc -> Sub808KitGenerator.generateRandom808Kit(Sub808Genre.DUB_REGGAE, rn, sc, r) },
                MixSlot('C', "CRD", "Dub Techno", false) { r, rn, sc -> ChordStabSynth.generateRandomChordKit(ChordStabGenre.DUB_TECHNO, rn, sc, r) },
                MixSlot('D', "SFX", "Dub Siren", false) { r, rn, sc -> DubSirenSynth.generateRandomSfxKit(DubSirenGenre.ROOTS_DUB_SIREN, rn, sc, r) }
            )
            MixtapeTemplate.CINEMA_WORLD -> listOf(
                MixSlot('A', "ASI", "Taiko", false) { r, rn, sc -> AsianPercSynth.generateRandomAsianPercKit(AsianPercGenre.TAIKO_MATSURI, rn, sc, r) },
                MixSlot('B', "PRC", "Frame Mem", false) { r, rn, sc -> MembraneDrumSynth.generateRandomMembraneKit(MembraneDrumGenre.TAIKO_CINEMA, rn, sc, r) },
                MixSlot('C', "LAT", "Latin Hand", false) { r, rn, sc -> HandPercSynth.generateRandomPercKit(HandPercGenre.SALSA_CUBANA, rn, sc, r) },
                MixSlot('D', "BRS", "Orch Brass", false) { r, rn, sc -> BrassHornSynth.generateRandomBrassKit(BrassHornGenre.ORCH_STAB, rn, sc, r) }
            )
        }

        mixtapeBuildJob = viewModelScope.launch(Dispatchers.Default) {
            _state.update {
                it.copy(
                    statusMessage = "MIXING ${slots.size} BANKS AT $bpm BPM..."
                )
            }
            val builtEntries = mutableMapOf<Char, BatchBankEntry>()
            slots.forEachIndexed { idx, slot ->
                ensureActive()
                val seedInt = kotlin.random.Random.nextInt(0x1000, 0x10000)
                val seedHex = "%04X".format(Locale.ROOT, seedInt)
                val rng = kotlin.random.Random(seedInt)
                val rawPads = slot.render(rng, rootNote, scale)
                val shaped = KitShaper.shapeKit(rawPads, dyn, tail, seedInt, color) { ensureActive() }
                val cfg = KitShapingConfig(dyn, tail, seedInt, color)
                builtEntries[slot.bank] = BatchBankEntry(
                    bankChar = slot.bank,
                    engineTag = slot.tag,
                    genreLabel = slot.genreLabel,
                    seedHex = seedHex,
                    suggestedBpm = bpm,
                    is808Kit = slot.is808,
                    pads = shaped,
                    shapingConfig = cfg
                )
                _state.update {
                    it.copy(
                        statusMessage = "BUILT BANK ${slot.bank} (${idx + 1}/${slots.size}): ${slot.tag} ${slot.genreLabel.uppercase()}"
                    )
                }
            }
            _state.update { st ->
                val nextQueue = (st.batchQueue + builtEntries).toSortedMap()
                st.copy(
                    batchQueue = nextQueue,
                    statusMessage = "MIXTAPE READY: ${template.name} -> BANKS ${builtEntries.keys.joinToString("")} @ $bpm BPM"
                )
            }
        }
    }

    fun packFavoriteVaultKitsToBatch() {
        val favorites = _state.value.savedKits.filter { it.isFavorite }.take(10)
        if (favorites.isEmpty()) {
            _state.update { it.copy(statusMessage = "NO FAVORITE KITS STARRED IN VAULT YET") }
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            val loaded = mutableMapOf<Char, BatchBankEntry>()
            favorites.forEachIndexed { idx, kit ->
                val pads = vaultStorage.loadKitPads(kit) ?: return@forEachIndexed
                val bankChar = 'A' + idx
                loaded[bankChar] = BatchBankEntry(
                    bankChar = bankChar,
                    engineTag = kit.engineTag,
                    genreLabel = kit.genreShort,
                    seedHex = kit.seedHex,
                    suggestedBpm = kit.suggestedBpm,
                    is808Kit = kit.engineTag.equals("808", ignoreCase = true),
                    pads = pads.map { it.kitPad }
                )
            }
            _state.update { st ->
                val nextQueue = (st.batchQueue + loaded).toSortedMap()
                st.copy(
                    batchQueue = nextQueue,
                    statusMessage = "PACKED ${loaded.size} STARRED VAULT KITS INTO BATCH QUEUE"
                )
            }
        }
    }

    fun removeBankFromQueue(bankChar: Char) {
        _state.update {
            val nextQueue = (it.batchQueue - bankChar).toSortedMap()
            it.copy(
                batchQueue = nextQueue,
                statusMessage = "REMOVED BANK $bankChar FROM QUEUE (${nextQueue.size} LEFT)"
            )
        }
    }

    fun clearBatchQueue() {
        _state.update { it.copy(batchQueue = emptyMap(), statusMessage = "BATCH QUEUE CLEARED") }
    }


    // === EXPORT CHECKBOX OPTIONS (USB 404 BANKS, 16B / 24B / 32F WAV, ZIP OR NOT) ===

    fun toggleExportUsb404Banks() {
        _state.update { cur ->
            val next = !cur.exportUsb404Banks
            // Ensure at least one export target remains checked
            if (!next && cur.exportWavFormats.isEmpty()) {
                cur.copy(exportUsb404Banks = false, exportWavFormats = setOf(WavBitFormat.PCM_16BIT))
            } else {
                cur.copy(exportUsb404Banks = next)
            }
        }
    }

    fun toggleExportWavFormat(format: WavBitFormat) {
        _state.update { cur ->
            val updated = if (format in cur.exportWavFormats) {
                cur.exportWavFormats - format
            } else {
                cur.exportWavFormats + format
            }
            if (updated.isEmpty() && !cur.exportUsb404Banks) {
                cur.copy(exportUsb404Banks = true, exportWavFormats = emptySet())
            } else {
                cur.copy(exportWavFormats = updated)
            }
        }
    }

    fun toggleExportAsZip() {
        _state.update { cur -> cur.copy(exportAsZip = !cur.exportAsZip) }
    }

    fun toggleExportStereo() {
        _state.update { cur -> cur.copy(exportStereo = !cur.exportStereo) }
    }

    fun prepareUnzippedExport(bankChar: Char) {
        val current = _state.value
        val tab = resolveExportTab(current)
        pendingLocalZipBank = bankChar
        pendingLocalZipTab = tab
        if (tab == 20 && !pendingCollectorUsbExported) {
            pendingCollectorBankIdx = current.activeCollectorBankIndex
        }
    }

    private fun buildKitFolderName(
        bankChar: Char,
        tab: Int,
        st: GeneratorUiState,
        collectorBankIdx: Int = st.activeCollectorBankIndex
    ): String {
        val collectorBank = st.collectorBanks.getOrNull(collectorBankIdx) ?: emptyList()
        val rawGenre = when (tab) {
            1 -> st.resolved808Genre.shortLabel
            2 -> st.resolvedFmGenre.shortLabel
            3 -> st.resolvedModalGenre.shortLabel
            4 -> st.resolvedChipGenre.shortLabel
            5 -> st.resolvedAdditiveGenre.shortLabel
            6 -> st.resolvedChordGenre.shortLabel
            7 -> st.resolvedPercGenre.shortLabel
            9 -> st.resolvedSfxGenre.shortLabel
            10 -> st.resolvedBentGenre.shortLabel
            11 -> st.resolvedHybridGenre.shortLabel
            12 -> st.resolvedMembraneGenre.shortLabel
            13 -> st.resolvedBrassGenre.shortLabel
            15 -> st.resolvedPluckGenre.shortLabel
            16 -> st.resolvedClubStabGenre.shortLabel
            17 -> st.resolvedAfricanPercGenre.shortLabel
            18 -> st.resolvedAsianPercGenre.shortLabel
            20 -> "BANK${collectorBankIdx + 1}"
            else -> st.resolvedDrumGenre.shortLabel
        }
        val seedHex = when (tab) {
            1 -> st.sub808SeedHex
            2 -> st.fmSeedHex
            3 -> st.modalSeedHex
            4 -> st.chipSeedHex
            5 -> st.additiveSeedHex
            6 -> st.chordSeedHex
            7 -> st.percSeedHex
            9 -> st.sfxSeedHex
            10 -> st.bentSeedHex
            11 -> st.hybridSeedHex
            12 -> st.membraneSeedHex
            13 -> st.brassSeedHex
            15 -> st.pluckSeedHex
            16 -> st.clubStabSeedHex
            17 -> st.africanPercSeedHex
            18 -> st.asianPercSeedHex
            20 -> "%02dP".format(Locale.ROOT, collectorBank.count { !it.isEmptyCollectorSlot() })
            else -> st.drumSeedHex
        }
        val prefix = when (tab) {
            1 -> "SP404_808"
            2 -> "SP404_FM"
            3 -> "SP404_MDL"
            4 -> "SP404_CHIP"
            5 -> "SP404_ADD"
            6 -> "SP404_CRD"
            7 -> "SP404_LAT"
            9 -> "SP404_SFX"
            10 -> "SP404_BNT"
            11 -> "SP404_HYB"
            12 -> "SP404_PRC"
            13 -> "SP404_BRS"
            15 -> "SP404_PLK"
            16 -> "SP404_STB"
            17 -> "SP404_AFR"
            18 -> "SP404_ASI"
            20 -> "SP404_PADS"
            else -> "SP404_VA"
        }
        val cleanGenre = rawGenre.replace(Regex("[^A-Za-z0-9]"), "").take(10).ifEmpty { "KIT" }
        return "${prefix}_BANK_${bankChar}_${cleanGenre}_$seedHex"
    }

    fun writeUnzippedKitToTreeUri(treeUri: Uri?) {
        if (treeUri == null) {
            val exported = takePendingCollectorUsbBanks()
            pendingCollectorBankIdx = -1
            if (exported.isNotEmpty()) {
                cleanExportedCollectorBanks(exported, "FOLDER EXPORT CANCELLED AFTER USB")
            } else {
                _state.update { it.copy(statusMessage = "FOLDER EXPORT CANCELLED") }
            }
            return
        }
        val current = _state.value
        if (current.isExporting) return
        val bank = pendingLocalZipBank
        val tab = pendingLocalZipTab
        val collectorBankIdx = if (tab == 20) {
            pendingCollectorBankIdx.coerceIn(0, (current.collectorBanks.size - 1).coerceAtLeast(0))
        } else {
            -1
        }
        val pads = when (tab) {
            1 -> current.sub808Pads
            2 -> current.fmPads
            3 -> current.modalPads
            4 -> current.chipPads
            5 -> current.additivePads
            6 -> current.chordPads
            7 -> current.percPads
            9 -> current.sfxPads
            10 -> current.bentPads
            11 -> current.hybridPads
            12 -> current.membranePads
            13 -> current.brassPads
            15 -> current.pluckPads
            16 -> current.clubStabPads
            17 -> current.africanPercPads
            18 -> current.asianPercPads
            20 -> current.collectorBanks.getOrNull(collectorBankIdx) ?: emptyList()
            else -> current.drumPads
        }
        if (pads.size != 16) {
            takePendingCollectorUsbBanks()
            pendingCollectorBankIdx = -1
            return
        }
        if (tab == 20 && pads.none { !it.isEmptyCollectorSlot() }) {
            takePendingCollectorUsbBanks()
            pendingCollectorBankIdx = -1
            _state.update { it.copy(statusMessage = "[PADS] BANK ${collectorBankIdx + 1} IS EMPTY") }
            return
        }
        val formats = current.exportWavFormats.ifEmpty { setOf(WavBitFormat.PCM_16BIT) }
        val (genreLabel, baseBpm, kindTag) = when (tab) {
            1 -> Triple("808_${current.resolved808Genre.shortLabel}", current.resolved808Genre.suggestedBpm(), "808")
            2 -> Triple("FM_${current.resolvedFmGenre.shortLabel}", current.resolvedFmGenre.suggestedBpm(), "FM")
            3 -> Triple("MDL_${current.resolvedModalGenre.shortLabel}", current.resolvedModalGenre.suggestedBpm(), "MDL")
            4 -> Triple("CHIP_${current.resolvedChipGenre.shortLabel}", current.resolvedChipGenre.suggestedBpm(), "CHIP")
            5 -> Triple("ADD_${current.resolvedAdditiveGenre.shortLabel}", current.resolvedAdditiveGenre.suggestedBpm(), "ADD")
            6 -> Triple("CRD_${current.resolvedChordGenre.shortLabel}", current.resolvedChordGenre.suggestedBpm(), "CRD")
            7 -> Triple("LAT_${current.resolvedPercGenre.shortLabel}", current.resolvedPercGenre.suggestedBpm(), "LAT")
            9 -> Triple("SFX_${current.resolvedSfxGenre.shortLabel}", current.resolvedSfxGenre.suggestedBpm(), "SFX")
            10 -> Triple("BNT_${current.resolvedBentGenre.shortLabel}", current.resolvedBentGenre.suggestedBpm(), "BNT")
            11 -> Triple("HYB_${current.resolvedHybridGenre.shortLabel}", current.resolvedHybridGenre.suggestedBpm(), "HYB")
            12 -> Triple("PRC_${current.resolvedMembraneGenre.shortLabel}", current.resolvedMembraneGenre.suggestedBpm(), "PRC")
            13 -> Triple("BRS_${current.resolvedBrassGenre.shortLabel}", current.resolvedBrassGenre.suggestedBpm(), "BRS")
            15 -> Triple("PLK_${current.resolvedPluckGenre.shortLabel}", current.resolvedPluckGenre.suggestedBpm(), "PLK")
            16 -> Triple("STB_${current.resolvedClubStabGenre.shortLabel}", current.resolvedClubStabGenre.suggestedBpm(), "STB")
            17 -> Triple("AFR_${current.resolvedAfricanPercGenre.shortLabel}", current.resolvedAfricanPercGenre.suggestedBpm(), "AFR")
            18 -> Triple("ASI_${current.resolvedAsianPercGenre.shortLabel}", current.resolvedAsianPercGenre.suggestedBpm(), "ASI")
            20 -> Triple("PADS_BANK${collectorBankIdx + 1}", current.activeBpm, "PADS")
            else -> Triple("VA_${current.resolvedDrumGenre.shortLabel}", current.resolvedDrumGenre.suggestedBpm(), "VA")
        }
        val bpm = current.grooveBpmOverride ?: baseBpm
        val folderName = buildKitFolderName(bank, tab, current, collectorBankIdx.coerceAtLeast(0))

        viewModelScope.launch(Dispatchers.IO) {
            _state.update { it.copy(isExporting = true, statusMessage = "WRITING WAV FOLDER $bank...") }
            val res = runCatchingCancellable {
                exporter.exportUnzippedToTreeUri(
                    treeUri = treeUri,
                    folderName = folderName,
                    bankChar = bank,
                    genreTag = genreLabel,
                    suggestedBpm = bpm,
                    pads = pads.map { it.kitPad },
                    formats = formats,
                    engineTag = if (kindTag == "CHIP") "CHP" else kindTag,
                    exportStereo = current.exportStereo,
                    shapingConfig = buildShapingConfig(current, tab),
                    groovePattern = resolveActiveGroovePattern(current),
                    swingOverride = current.grooveSwingOverride
                )
            }
            val fmtTags = formats.joinToString("+") { it.shortTag }
            _state.update {
                it.copy(
                    isExporting = false,
                    statusMessage = res.fold(
                        onSuccess = { count -> "OK: SAVED $count WAVs ($fmtTags) -> $folderName" },
                        onFailure = { err -> "ERR: ${err.message ?: "FOLDER WRITE FAIL"}" }
                    )
                )
            }
            if (tab == 20 && collectorBankIdx >= 0) {
                val exported = (if (res.isSuccess) listOf(collectorBankIdx to pads.map { it.kitPad }) else emptyList()) +
                    takePendingCollectorUsbBanks()
                pendingCollectorBankIdx = -1
                cleanExportedCollectorBanks(exported)
            } else {
                takePendingCollectorUsbBanks()
                pendingCollectorBankIdx = -1
            }
        }
    }

    fun writeBatchUnzippedToTreeUri(treeUri: Uri?) {
        val current = _state.value
        val snapshots = batchCollectorSnapshots(current.batchQueue.values)
        if (treeUri == null) {
            val exported = takePendingCollectorUsbBanks()
            if (exported.isNotEmpty()) {
                cleanExportedCollectorBanks(exported, "BATCH FOLDER CANCELLED AFTER USB")
            } else {
                _state.update { it.copy(statusMessage = "BATCH FOLDER CANCELLED") }
            }
            return
        }
        if (current.isExporting) return
        val entries = current.batchQueue.values.toList()
        if (entries.isEmpty()) {
            takePendingCollectorUsbBanks()
            return
        }
        val formats = current.exportWavFormats.ifEmpty { setOf(WavBitFormat.PCM_16BIT) }

        viewModelScope.launch(Dispatchers.IO) {
            _state.update { it.copy(isExporting = true, statusMessage = "WRITING ${entries.size}-BANK WAV FOLDERS...") }
            val res = runCatchingCancellable {
                exporter.exportBatchUnzippedToTreeUri(
                    treeUri = treeUri,
                    projectNum1Based = current.targetProject,
                    entries = entries,
                    formats = formats,
                    exportStereo = current.exportStereo,
                    groovePattern = resolveActiveGroovePattern(current),
                    swingOverride = current.grooveSwingOverride
                )
            }
            val fmtTags = formats.joinToString("+") { it.shortTag }
            _state.update {
                it.copy(
                    isExporting = false,
                    statusMessage = res.fold(
                        onSuccess = { count -> "OK: SAVED $count WAVs ($fmtTags) FOR ${entries.size} BANKS" },
                        onFailure = { err -> "ERR: ${err.message ?: "BATCH FOLDER FAIL"}" }
                    )
                )
            }
            val exported = (if (res.isSuccess) snapshots else emptyList()) +
                takePendingCollectorUsbBanks()
            cleanExportedCollectorBanks(exported)
        }
    }

    fun prepareBatchZipFilename(): String {
        val current = _state.value
        val banksTag = current.batchQueue.keys.joinToString("")
        return "SP404_PRJ%02d_BATCH_%s.zip".format(Locale.ROOT, current.targetProject, banksTag.ifEmpty { "SESSION" })
    }

    fun writeBatchZipToUri(uri: Uri?) {
        val current = _state.value
        val snapshots = batchCollectorSnapshots(current.batchQueue.values)
        if (uri == null) {
            val exported = takePendingCollectorUsbBanks()
            if (exported.isNotEmpty()) {
                cleanExportedCollectorBanks(exported, "BATCH EXPORT CANCELLED AFTER USB")
            } else {
                _state.update { it.copy(statusMessage = "BATCH EXPORT CANCELLED") }
            }
            return
        }
        if (current.isExporting) return
        val entries = current.batchQueue.values.toList()
        if (entries.isEmpty()) {
            takePendingCollectorUsbBanks()
            return
        }

        viewModelScope.launch(Dispatchers.IO) {
            _state.update { it.copy(isExporting = true, statusMessage = "WRITING ${entries.size}-BANK ZIP...") }
            val res = runCatchingCancellable {
                val out = getApplication<Application>().contentResolver.openOutputStream(uri)
                    ?: throw IllegalStateException("Cannot open destination URI")
                out.use { stream ->
                    exporter.exportBatchLocalZip(
                        outputStream = stream,
                        projectNum1Based = current.targetProject,
                        entries = entries,
                        formats = current.exportWavFormats,
                        exportStereo = current.exportStereo,
                        groovePattern = resolveActiveGroovePattern(current),
                        swingOverride = current.grooveSwingOverride
                    )
                }
            }
            _state.update {
                it.copy(
                    isExporting = false,
                    statusMessage = res.fold(
                        onSuccess = { "OK: SAVED ${entries.size}-BANK ZIP (${entries.joinToString("") { e -> e.bankChar.toString() }})" },
                        onFailure = { err -> "ERR: ${err.message ?: "BATCH ZIP FAIL"}" }
                    )
                )
            }
            val exported = (if (res.isSuccess) snapshots else emptyList()) +
                takePendingCollectorUsbBanks()
            cleanExportedCollectorBanks(exported)
        }
    }

    fun exportBatchQueueToSp404(
        onNeedUsbPermission: (UsbDevice) -> Unit,
        deferCollectorCleanup: Boolean = false,
        onCompleted: () -> Unit = {}
    ) {
        val device = exporter.findSp404Device()
        if (device == null) {
            _state.update { it.copy(usbConnected = false, statusMessage = "ERR: SP-404MKII NOT FOUND ON USB") }
            return
        }
        if (!exporter.hasPermission(device)) {
            onNeedUsbPermission(device)
            return
        }
        var started = false
        var currentSnap: GeneratorUiState? = null
        _state.update { st ->
            if (st.isExporting || st.batchQueue.isEmpty()) st
            else {
                started = true
                currentSnap = st
                st.copy(isExporting = true, statusMessage = "BATCH CONNECTING USB...")
            }
        }
        val current = currentSnap ?: return
        if (!started) return
        val entries = current.batchQueue.values.toList()
        val snapshots = batchCollectorSnapshots(entries)

        viewModelScope.launch {
            val result = exporter.exportBatchBanks(
                device = device,
                projectNum1Based = current.targetProject,
                entries = entries,
                mode = if (current.exportTarget == UsbExportTarget.LOCAL_SD_ZIP) UsbExportTarget.DIRECT_BANK else current.exportTarget,
                busFxMode = current.busFxMode,
                exportStereo = current.exportStereo
            ) { cur, total, msg ->
                _state.update { it.copy(statusMessage = "[$cur/$total] $msg") }
            }
            _state.update {
                it.copy(
                    isExporting = false,
                    statusMessage = result.fold(
                        onSuccess = { "OK: ${entries.size} BANKS (${entries.joinToString("") { e -> e.bankChar.toString() }}) EXPORTED" },
                        onFailure = { err -> "ERR: ${err.message ?: "BATCH USB FAIL"}" }
                    )
                )
            }
            if (result.isSuccess) {
                if (snapshots.isNotEmpty()) {
                    if (deferCollectorCleanup) {
                        pendingCollectorUsbBanks.set(snapshots)
                    } else {
                        takePendingCollectorUsbBanks()
                        cleanExportedCollectorBanks(snapshots)
                    }
                }
                onCompleted()
            }
        }
    }

    fun prepareLocalZipFilename(bankChar: Char): String {
        val current = _state.value
        val tab = resolveExportTab(current)
        pendingLocalZipBank = bankChar
        pendingLocalZipTab = tab
        if (tab == 20 && !pendingCollectorUsbExported) {
            pendingCollectorBankIdx = current.activeCollectorBankIndex
        }
        val collectorBankIdx = if (tab == 20) pendingCollectorBankIdx else 0
        val collectorBank = current.collectorBanks.getOrNull(collectorBankIdx) ?: emptyList()
        val rawGenre = when (tab) {
            1 -> current.resolved808Genre.shortLabel
            2 -> current.resolvedFmGenre.shortLabel
            3 -> current.resolvedModalGenre.shortLabel
            4 -> current.resolvedChipGenre.shortLabel
            5 -> current.resolvedAdditiveGenre.shortLabel
            6 -> current.resolvedChordGenre.shortLabel
            7 -> current.resolvedPercGenre.shortLabel
            9 -> current.resolvedSfxGenre.shortLabel
            10 -> current.resolvedBentGenre.shortLabel
            11 -> current.resolvedHybridGenre.shortLabel
            12 -> current.resolvedMembraneGenre.shortLabel
            13 -> current.resolvedBrassGenre.shortLabel
            15 -> current.resolvedPluckGenre.shortLabel
            16 -> current.resolvedClubStabGenre.shortLabel
            17 -> current.resolvedAfricanPercGenre.shortLabel
            18 -> current.resolvedAsianPercGenre.shortLabel
            20 -> "BANK${collectorBankIdx + 1}"
            else -> current.resolvedDrumGenre.shortLabel
        }
        val seedHex = when (tab) {
            1 -> current.sub808SeedHex
            2 -> current.fmSeedHex
            3 -> current.modalSeedHex
            4 -> current.chipSeedHex
            5 -> current.additiveSeedHex
            6 -> current.chordSeedHex
            7 -> current.percSeedHex
            9 -> current.sfxSeedHex
            10 -> current.bentSeedHex
            11 -> current.hybridSeedHex
            12 -> current.membraneSeedHex
            13 -> current.brassSeedHex
            15 -> current.pluckSeedHex
            16 -> current.clubStabSeedHex
            17 -> current.africanPercSeedHex
            18 -> current.asianPercSeedHex
            20 -> "%02dP".format(Locale.ROOT, collectorBank.count { !it.isEmptyCollectorSlot() })
            else -> current.drumSeedHex
        }
        val prefix = when (tab) {
            1 -> "SP404_808"
            2 -> "SP404_FM"
            3 -> "SP404_MDL"
            4 -> "SP404_CHIP"
            5 -> "SP404_ADD"
            6 -> "SP404_CRD"
            7 -> "SP404_LAT"
            9 -> "SP404_SFX"
            10 -> "SP404_BNT"
            11 -> "SP404_HYB"
            12 -> "SP404_PRC"
            13 -> "SP404_BRS"
            15 -> "SP404_PLK"
            16 -> "SP404_STB"
            17 -> "SP404_AFR"
            18 -> "SP404_ASI"
            20 -> "SP404_PADS"
            else -> "SP404_VA"
        }
        val cleanGenre = rawGenre.replace(Regex("[^A-Za-z0-9]"), "").take(10).ifEmpty { "KIT" }
        return "${prefix}_BANK_${bankChar}_${cleanGenre}_$seedHex.zip"
    }

    fun writeLocalZipToUri(uri: Uri?) {
        if (uri == null) {
            val exported = takePendingCollectorUsbBanks()
            pendingCollectorBankIdx = -1
            if (exported.isNotEmpty()) {
                cleanExportedCollectorBanks(exported, "ZIP EXPORT CANCELLED AFTER USB")
            } else {
                _state.update { it.copy(statusMessage = "EXPORT CANCELLED") }
            }
            return
        }
        val current = _state.value
        if (current.isExporting) return
        val bank = pendingLocalZipBank
        val tab = pendingLocalZipTab
        val collectorBankIdx = if (tab == 20) {
            pendingCollectorBankIdx.coerceIn(0, (current.collectorBanks.size - 1).coerceAtLeast(0))
        } else {
            -1
        }
        val pads = when (tab) {
            1 -> current.sub808Pads
            2 -> current.fmPads
            3 -> current.modalPads
            4 -> current.chipPads
            5 -> current.additivePads
            6 -> current.chordPads
            7 -> current.percPads
            9 -> current.sfxPads
            10 -> current.bentPads
            11 -> current.hybridPads
            12 -> current.membranePads
            13 -> current.brassPads
            15 -> current.pluckPads
            16 -> current.clubStabPads
            17 -> current.africanPercPads
            18 -> current.asianPercPads
            20 -> current.collectorBanks.getOrNull(collectorBankIdx) ?: emptyList()
            else -> current.drumPads
        }
        if (pads.size != 16) {
            takePendingCollectorUsbBanks()
            pendingCollectorBankIdx = -1
            return
        }
        if (tab == 20 && pads.none { !it.isEmptyCollectorSlot() }) {
            takePendingCollectorUsbBanks()
            pendingCollectorBankIdx = -1
            _state.update { it.copy(statusMessage = "[PADS] BANK ${collectorBankIdx + 1} IS EMPTY") }
            return
        }

        val (genreLabel, baseBpm, kindTag) = when (tab) {
            1 -> Triple("808_${current.resolved808Genre.shortLabel}", current.resolved808Genre.suggestedBpm(), "808")
            2 -> Triple("FM_${current.resolvedFmGenre.shortLabel}", current.resolvedFmGenre.suggestedBpm(), "FM")
            3 -> Triple("MDL_${current.resolvedModalGenre.shortLabel}", current.resolvedModalGenre.suggestedBpm(), "MDL")
            4 -> Triple("CHIP_${current.resolvedChipGenre.shortLabel}", current.resolvedChipGenre.suggestedBpm(), "CHIP")
            5 -> Triple("ADD_${current.resolvedAdditiveGenre.shortLabel}", current.resolvedAdditiveGenre.suggestedBpm(), "ADD")
            6 -> Triple("CRD_${current.resolvedChordGenre.shortLabel}", current.resolvedChordGenre.suggestedBpm(), "CRD")
            7 -> Triple("LAT_${current.resolvedPercGenre.shortLabel}", current.resolvedPercGenre.suggestedBpm(), "LAT")
            9 -> Triple("SFX_${current.resolvedSfxGenre.shortLabel}", current.resolvedSfxGenre.suggestedBpm(), "SFX")
            10 -> Triple("BNT_${current.resolvedBentGenre.shortLabel}", current.resolvedBentGenre.suggestedBpm(), "BNT")
            11 -> Triple("HYB_${current.resolvedHybridGenre.shortLabel}", current.resolvedHybridGenre.suggestedBpm(), "HYB")
            12 -> Triple("PRC_${current.resolvedMembraneGenre.shortLabel}", current.resolvedMembraneGenre.suggestedBpm(), "PRC")
            13 -> Triple("BRS_${current.resolvedBrassGenre.shortLabel}", current.resolvedBrassGenre.suggestedBpm(), "BRS")
            15 -> Triple("PLK_${current.resolvedPluckGenre.shortLabel}", current.resolvedPluckGenre.suggestedBpm(), "PLK")
            16 -> Triple("STB_${current.resolvedClubStabGenre.shortLabel}", current.resolvedClubStabGenre.suggestedBpm(), "STB")
            17 -> Triple("AFR_${current.resolvedAfricanPercGenre.shortLabel}", current.resolvedAfricanPercGenre.suggestedBpm(), "AFR")
            18 -> Triple("ASI_${current.resolvedAsianPercGenre.shortLabel}", current.resolvedAsianPercGenre.suggestedBpm(), "ASI")
            20 -> Triple("PADS_BANK${collectorBankIdx + 1}", current.activeBpm, "PADS")
            else -> Triple("VA_${current.resolvedDrumGenre.shortLabel}", current.resolvedDrumGenre.suggestedBpm(), "VA")
        }
        val bpm = current.grooveBpmOverride ?: baseBpm

        viewModelScope.launch(Dispatchers.IO) {
            _state.update { it.copy(isExporting = true, statusMessage = "WRITING ZIP BANK $bank...") }
            val res = runCatchingCancellable {
                val out = getApplication<Application>().contentResolver.openOutputStream(uri)
                    ?: throw IllegalStateException("Cannot open destination URI")
                out.use { stream ->
                    exporter.exportLocalZip(
                        outputStream = stream,
                        bankChar = bank,
                        genreTag = genreLabel,
                        suggestedBpm = bpm,
                        pads = pads.map { it.kitPad },
                        formats = current.exportWavFormats,
                        engineTag = if (kindTag == "CHIP") "CHP" else kindTag,
                        exportStereo = current.exportStereo,
                        shapingConfig = buildShapingConfig(current, tab),
                        groovePattern = resolveActiveGroovePattern(current),
                        swingOverride = current.grooveSwingOverride
                    )
                }
            }
            _state.update {
                it.copy(
                    isExporting = false,
                    statusMessage = res.fold(
                        onSuccess = { "OK: SAVED $kindTag ZIP -> BANK $bank" },
                        onFailure = { err -> "ERR: ${err.message ?: "ZIP FAIL"}" }
                    )
                )
            }
            if (tab == 20 && collectorBankIdx >= 0) {
                val exported = (if (res.isSuccess) listOf(collectorBankIdx to pads.map { it.kitPad }) else emptyList()) +
                    takePendingCollectorUsbBanks()
                pendingCollectorBankIdx = -1
                cleanExportedCollectorBanks(exported)
            } else {
                takePendingCollectorUsbBanks()
                pendingCollectorBankIdx = -1
            }
        }
    }

    fun exportActiveKitToSp404Bank(
        bankChar: Char,
        onNeedUsbPermission: (UsbDevice) -> Unit,
        deferCollectorCleanup: Boolean = false,
        onCompleted: () -> Unit = {}
    ) {
        val device = exporter.findSp404Device()
        if (device == null) {
            _state.update { it.copy(usbConnected = false, statusMessage = "ERR: SP-404MKII NOT FOUND ON USB") }
            return
        }
        if (!exporter.hasPermission(device)) {
            onNeedUsbPermission(device)
            return
        }

        val current = _state.value
        val tab = resolveExportTab(current)
        val collectorBankIdx = if (tab == 20) current.activeCollectorBankIndex else -1
        val pads = when (tab) {
            1 -> current.sub808Pads
            2 -> current.fmPads
            3 -> current.modalPads
            4 -> current.chipPads
            5 -> current.additivePads
            6 -> current.chordPads
            7 -> current.percPads
            9 -> current.sfxPads
            10 -> current.bentPads
            11 -> current.hybridPads
            12 -> current.membranePads
            13 -> current.brassPads
            15 -> current.pluckPads
            16 -> current.clubStabPads
            17 -> current.africanPercPads
            18 -> current.asianPercPads
            20 -> current.collectorBanks.getOrNull(collectorBankIdx) ?: emptyList()
            else -> current.drumPads
        }
        if (current.isExporting || pads.size != 16) return
        if (tab == 20 && pads.none { !it.isEmptyCollectorSlot() }) {
            _state.update { it.copy(statusMessage = "[PADS] BANK ${collectorBankIdx + 1} IS EMPTY") }
            return
        }

        val (baseBpm, genreTag, kindTag) = when (tab) {
            1 -> Triple(current.resolved808Genre.suggestedBpm(), "808_${current.resolved808Genre.shortLabel}", "808")
            2 -> Triple(current.resolvedFmGenre.suggestedBpm(), "FM_${current.resolvedFmGenre.shortLabel}", "FM")
            3 -> Triple(current.resolvedModalGenre.suggestedBpm(), "MDL_${current.resolvedModalGenre.shortLabel}", "MDL")
            4 -> Triple(current.resolvedChipGenre.suggestedBpm(), "CHIP_${current.resolvedChipGenre.shortLabel}", "CHIP")
            5 -> Triple(current.resolvedAdditiveGenre.suggestedBpm(), "ADD_${current.resolvedAdditiveGenre.shortLabel}", "ADD")
            6 -> Triple(current.resolvedChordGenre.suggestedBpm(), "CRD_${current.resolvedChordGenre.shortLabel}", "CRD")
            7 -> Triple(current.resolvedPercGenre.suggestedBpm(), "LAT_${current.resolvedPercGenre.shortLabel}", "LAT")
            9 -> Triple(current.resolvedSfxGenre.suggestedBpm(), "SFX_${current.resolvedSfxGenre.shortLabel}", "SFX")
            10 -> Triple(current.resolvedBentGenre.suggestedBpm(), "BNT_${current.resolvedBentGenre.shortLabel}", "BNT")
            11 -> Triple(current.resolvedHybridGenre.suggestedBpm(), "HYB_${current.resolvedHybridGenre.shortLabel}", "HYB")
            12 -> Triple(current.resolvedMembraneGenre.suggestedBpm(), "PRC_${current.resolvedMembraneGenre.shortLabel}", "PRC")
            13 -> Triple(current.resolvedBrassGenre.suggestedBpm(), "BRS_${current.resolvedBrassGenre.shortLabel}", "BRS")
            15 -> Triple(current.resolvedPluckGenre.suggestedBpm(), "PLK_${current.resolvedPluckGenre.shortLabel}", "PLK")
            16 -> Triple(current.resolvedClubStabGenre.suggestedBpm(), "STB_${current.resolvedClubStabGenre.shortLabel}", "STB")
            17 -> Triple(current.resolvedAfricanPercGenre.suggestedBpm(), "AFR_${current.resolvedAfricanPercGenre.shortLabel}", "AFR")
            18 -> Triple(current.resolvedAsianPercGenre.suggestedBpm(), "ASI_${current.resolvedAsianPercGenre.shortLabel}", "ASI")
            20 -> Triple(current.activeBpm, "PADS_BANK${collectorBankIdx + 1}", "PADS")
            else -> Triple(current.resolvedDrumGenre.suggestedBpm(), "VA_${current.resolvedDrumGenre.shortLabel}", "VA")
        }
        val bpm = current.grooveBpmOverride ?: baseBpm

        var started = false
        _state.update { st ->
            if (st.isExporting) st
            else {
                started = true
                st.copy(isExporting = true, statusMessage = "CONNECTING USB...")
            }
        }
        if (!started) return
        viewModelScope.launch {
            val result = exporter.exportBank(
                device = device,
                projectNum1Based = current.targetProject,
                targetBank = bankChar,
                pads = pads.map { it.kitPad },
                mode = if (current.exportTarget == UsbExportTarget.LOCAL_SD_ZIP) UsbExportTarget.DIRECT_BANK else current.exportTarget,
                busFxMode = current.busFxMode,
                is808Kit = (tab == 1),
                suggestedBpm = bpm,
                genreTag = genreTag,
                exportStereo = current.exportStereo
            ) { cur, total, msg ->
                _state.update { it.copy(statusMessage = "[$cur/$total] $msg") }
            }

            _state.update {
                it.copy(
                    isExporting = false,
                    statusMessage = result.fold(
                        onSuccess = { "OK: $kindTag BANK $bankChar ($bpm BPM) EXPORTED" },
                        onFailure = { err -> "ERR: ${err.message ?: "USB FAIL"}" }
                    )
                )
            }
            if (result.isSuccess) {
                if (tab == 20 && collectorBankIdx >= 0) {
                    if (deferCollectorCleanup) {
                        pendingCollectorBankIdx = collectorBankIdx
                        pendingCollectorUsbBanks.set(listOf(collectorBankIdx to pads.map { it.kitPad }))
                    } else {
                        pendingCollectorBankIdx = -1
                        takePendingCollectorUsbBanks()
                        cleanExportedCollectorBanks(listOf(collectorBankIdx to pads.map { it.kitPad }))
                    }
                }
                onCompleted()
            }
        }
    }

    fun updateOptions(
        exportTarget: UsbExportTarget = _state.value.exportTarget,
        busFxMode: BusFxRoutingMode = _state.value.busFxMode,
        midiLiveTarget: UsbMidiLiveTarget = _state.value.midiLiveTarget,
        tailLimitMode: TailLimitMode = _state.value.tailLimitMode,
        dynamicsMode: KitDynamicsMode = _state.value.dynamicsMode,
        masterColorMode: MasterColorMode = _state.value.masterColorMode,
        orientationMode: ScreenOrientationMode = _state.value.orientationMode,
        targetProject: Int = _state.value.targetProject,
        rootNote: Int = _state.value.rootNote,
        selectedScale: MusicalScale = _state.value.selectedScale,
        keepLocks: Boolean = _state.value.keepLocksOnGenreChange,
        autoRoll: Boolean = _state.value.autoRollOnGenreChange,
        theme: AsciiTheme = _state.value.asciiTheme,
        haptics: Boolean = _state.value.hapticsEnabled
    ) {
        val before = _state.value
        val prevMidi = before.midiLiveTarget
        val prevColor = before.masterColorMode
        val prevTail = before.tailLimitMode
        val prevDynamics = before.dynamicsMode
        val prevRoot = before.rootNote
        val prevScale = before.selectedScale
        val clampedRoot = rootNote.coerceIn(36, 47)

        _state.update {
            it.copy(
                exportTarget = exportTarget,
                busFxMode = busFxMode,
                midiLiveTarget = midiLiveTarget,
                tailLimitMode = tailLimitMode,
                dynamicsMode = dynamicsMode,
                masterColorMode = masterColorMode,
                orientationMode = orientationMode,
                targetProject = targetProject.coerceIn(1, 16),
                rootNote = clampedRoot,
                selectedScale = selectedScale,
                keepLocksOnGenreChange = keepLocks,
                autoRollOnGenreChange = autoRoll,
                asciiTheme = theme,
                hapticsEnabled = haptics
            )
        }
        if (midiLiveTarget != prevMidi) {
            if (midiLiveTarget == UsbMidiLiveTarget.OFF && !_state.value.midiClockSyncEnabled) {
                midiTrigger.close()
            } else {
                midiTrigger.ensureConnected()
            }
        }
        if ((masterColorMode != prevColor ||
            tailLimitMode != prevTail ||
            dynamicsMode != prevDynamics ||
            clampedRoot != prevRoot ||
            selectedScale != prevScale) &&
            _state.value.activeTab != 20
        ) {
            rollActiveKit()
        } else {
            persistAsync()
        }
    }

    override fun onCleared() {
        grooveJob?.cancel()
        drumRollJob?.cancel()
        sub808RollJob?.cancel()
        fmRollJob?.cancel()
        modalRollJob?.cancel()
        chipRollJob?.cancel()
        additiveRollJob?.cancel()
        chordRollJob?.cancel()
        percRollJob?.cancel()
        sfxRollJob?.cancel()
        bentRollJob?.cancel()
        hybridRollJob?.cancel()
        membraneRollJob?.cancel()
        brassRollJob?.cancel()
        pluckRollJob?.cancel()
        clubStabRollJob?.cancel()
        africanPercRollJob?.cancel()
        asianPercRollJob?.cancel()
        tweakJob?.cancel()
        smpPullJob?.cancel()
        mixtapeBuildJob?.cancel()
        padFlashJobs.values.forEach { it.cancel() }
        previewPlayer.shutdown()
        midiTrigger.close()
        powerMonitor.cleanup()
        super.onCleared()
    }

    private inline fun <T> runCatchingCancellable(block: () -> T): Result<T> =
        try {
            Result.success(block())
        } catch (c: CancellationException) {
            throw c
        } catch (t: Throwable) {
            Result.failure(t)
        }
}
