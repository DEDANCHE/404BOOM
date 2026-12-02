package com.dedanche.sp404companion.ui.screens

import android.hardware.usb.UsbDevice
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dedanche.sp404companion.core.audio.*
import com.dedanche.sp404companion.core.storage.KitShareCodec
import com.dedanche.sp404companion.core.storage.PresetVaultFilter
import com.dedanche.sp404companion.core.usb.*
import com.dedanche.sp404companion.ui.viewmodel.*
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
internal fun AsciiPadTweakBar(
    state: GeneratorUiState,
    isLandscape: Boolean,
    fg: Color,
    bg: Color,
    dim: Color,
    accent: Color,
    onTweak: (pitchDeltaSemis: Float, decayMult: Float, toneMult: Float, driveDelta: Float, punchDelta: Float, resDelta: Float) -> Unit,
    onRerollPad: () -> Unit,
    onMutatePad: () -> Unit,
    onToggleMuteGroup: () -> Unit,
    onToggleAbPad: () -> Unit = {},
    onUndoPad: () -> Unit = {},
    onCycleAddMode: () -> Unit = {},
    onCycleAddFormant: () -> Unit = {},
    onCycleAddOddEven: () -> Unit = {},
    onCycleChipWaveform: () -> Unit = {},
    onCycleChipBitDepth: () -> Unit = {},
    onCycleChipClockMode: () -> Unit = {},
    onCycleFm: (FmPadParameter, Int) -> Unit = { _, _ -> },
    onToggleFmGroove: () -> Unit = {},
    onCycleMalletInstrument: () -> Unit = {},
    onCycleMalletBuzz: () -> Unit = {},
    onCycleMalletArticulation: () -> Unit = {},
    onCycleMalletStrike: () -> Unit = {},
    onCycleMalletMotor: (Boolean) -> Unit = {},
    onCycleMalletTubeTuning: () -> Unit = {},
    malletPedalOpen: Boolean = true,
    onToggleMalletPedal: () -> Unit = {},
    onCycleSfx2Voice: () -> Unit = {},
    onCycleSfx2Variant: () -> Unit = {},
    onCycleVintagePreset: () -> Unit = {},
    onToggleVintageMode: () -> Unit = {},
    onCycleVintageStyle: () -> Unit = {},
    onToggleVintageReverse: () -> Unit = {}
) {
    val idx = state.selectedPadIndex.coerceIn(0, 15)
    val slot = state.activePads.getOrNull(idx)
    val kitPad = slot?.kitPad
    val activePad = kitPad?.takeIf { !slot.isEmptyCollectorSlot() }
    val hasPad = activePad != null
    val (padName, telemetry, tweakVals) = remember(activePad) {
        if (activePad != null) {
            Triple(activePad.name.uppercase(), activePad.telemetrySummary(), activePad.tweakDisplayValues())
        } else {
            Triple("EMPTY", "EMPTY SLOT", TweakDisplayValues("---", "---", "---", "---", "---", "---"))
        }
    }
    val isChoke = (activePad?.muteGroup ?: 0) > 0
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, accent)
            .background(bg)
            .padding(horizontal = 6.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "[TWK] PAD %02d: %s".format(Locale.ROOT, idx + 1, padName),
                    color = accent,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = telemetry,
                    color = if (hasPad) fg else dim,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 9.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            val canEdit = hasPad && !state.isExporting
            Row(
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (state.isGroovePlaying) "[STOP]" else "[PLAY]",
                    color = if (state.isGroovePlaying) bg else accent,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .border(1.dp, accent)
                        .background(if (state.isGroovePlaying) accent else Color.Transparent)
                        .clickable(onClick = onToggleFmGroove)
                        .padding(horizontal = 5.dp, vertical = 2.dp)
                )
                if (state.canUndoSelectedPad && canEdit) {
                    val isOrig = state.isAbComparingOriginal
                    Text(
                        text = if (isOrig) "[A*]" else "[A/B]",
                        color = if (isOrig) bg else accent,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .border(1.dp, accent)
                            .background(if (isOrig) accent else Color.Transparent)
                            .clickable(onClick = onToggleAbPad)
                            .padding(horizontal = 4.dp, vertical = 2.dp)
                    )
                    Text(
                        text = "[UND]",
                        color = fg,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .border(1.dp, dim)
                            .clickable(onClick = onUndoPad)
                            .padding(horizontal = 4.dp, vertical = 2.dp)
                    )
                }
                Text(
                    text = if (isChoke) "[MG${kitPad?.muteGroup}]" else "[FREE]",
                    color = if (!canEdit) dim.copy(alpha = 0.45f) else if (isChoke) bg else fg,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .border(1.dp, if (!canEdit) dim.copy(alpha = 0.45f) else if (isChoke) accent else dim)
                        .background(if (canEdit && isChoke) accent else Color.Transparent)
                        .clickable(enabled = canEdit, onClick = onToggleMuteGroup)
                        .padding(horizontal = 5.dp, vertical = 2.dp)
                )
                Text(
                    text = "[MUTATE]",
                    color = if (canEdit) fg else dim.copy(alpha = 0.45f),
                    fontFamily = FontFamily.Monospace,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .border(1.dp, if (canEdit) dim else dim.copy(alpha = 0.45f))
                        .clickable(enabled = canEdit, onClick = onMutatePad)
                        .padding(horizontal = 5.dp, vertical = 2.dp)
                )
                if (!state.isPadsTab) {
                    val rerollRed = if (bg.luminance() > 0.5f) Color(0xFFD32F2F) else Color(0xFFFF5252)
                    Text(
                        text = "[REROLL]",
                        color = if (canEdit) rerollRed else dim.copy(alpha = 0.45f),
                        fontFamily = FontFamily.Monospace,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .border(1.dp, if (canEdit) rerollRed else dim.copy(alpha = 0.45f))
                            .clickable(enabled = canEdit, onClick = onRerollPad)
                            .padding(horizontal = 5.dp, vertical = 2.dp)
                    )
                }
            }
        }
        val canTweak = hasPad && !state.isExporting
        val addPatch = kitPad?.additivePatch
        if (addPatch != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "[SPEC: ${addPatch.spectralMode.label.uppercase()}]",
                    color = accent,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .border(1.dp, accent)
                        .clickable(enabled = canTweak, onClick = onCycleAddMode)
                        .padding(horizontal = 5.dp, vertical = 2.dp)
                )
                Text(
                    text = "[FRM: ${(addPatch.formantDepth * 100f).roundToInt()}%]",
                    color = fg,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    modifier = Modifier
                        .border(1.dp, dim)
                        .clickable(enabled = canTweak, onClick = onCycleAddFormant)
                        .padding(horizontal = 5.dp, vertical = 2.dp)
                )
                val oddTag = when {
                    addPatch.oddEvenBalance < -0.3f -> "ODD"
                    addPatch.oddEvenBalance > 0.3f -> "EVEN"
                    else -> "BAL"
                }
                Text(
                    text = "[HARM: $oddTag]",
                    color = fg,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    modifier = Modifier
                        .border(1.dp, dim)
                        .clickable(enabled = canTweak, onClick = onCycleAddOddEven)
                        .padding(horizontal = 5.dp, vertical = 2.dp)
                )
            }
        }
        val chipPatch = kitPad?.chipPatch
        val isRegisterApu = chipPatch?.usesRegisterChip == true
        if (chipPatch != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "[WAVE: ${chipWaveformTag(chipPatch)}]",
                    color = accent,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    modifier = Modifier
                        .border(1.dp, accent)
                        .clickable(enabled = canTweak, onClick = onCycleChipWaveform)
                        .padding(horizontal = 5.dp, vertical = 2.dp)
                )
                Text(
                    text = when {
                        chipPatch.dmgApu -> "[DMG-01]"
                        chipPatch.megaDrivePsg -> "[MD PSG]"
                        chipPatch.sid6581 -> "[SID 6581]"
                        chipPatch.pokeyProgramVersion != 0 -> "[POKEY NTSC]"
                        isRegisterApu -> "[2A03 NTSC]"
                        else -> "[DAC: ${chipPatch.bitDepth}B]"
                    },
                    color = fg,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    modifier = Modifier
                        .border(1.dp, dim)
                        .clickable(enabled = canTweak && !isRegisterApu, onClick = onCycleChipBitDepth)
                        .padding(horizontal = 5.dp, vertical = 2.dp)
                )
                if (!isRegisterApu) Text(
                    text = "[CLK: ${chipClockModeTag(chipPatch)}]",
                    color = if (chipPatch.sidNonlinearFilter) accent else fg,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    modifier = Modifier
                        .border(1.dp, if (chipPatch.sidNonlinearFilter) accent else dim)
                        .clickable(enabled = canTweak && !isRegisterApu, onClick = onCycleChipClockMode)
                        .padding(horizontal = 5.dp, vertical = 2.dp)
                )
            }
        }
        kitPad?.fmPatch?.let { patch ->
            FmPadTimbreControls(
                patch, idx, fg, dim, accent, canTweak,
                state.isGroovePlaying, onToggleFmGroove, onCycleFm
            )
        }
        val malletPatch = kitPad?.malletPatch
        if (malletPatch != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "[INST: ${malletPatch.instrument.label.uppercase()}]",
                    color = accent,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    modifier = Modifier
                        .border(1.dp, accent)
                        .clickable(enabled = canTweak, onClick = onCycleMalletInstrument)
                        .padding(horizontal = 5.dp, vertical = 2.dp)
                )
                PadTimbreControl("[POS ${(malletPatch.strikePosition * 100f).roundToInt()}%]", fg, dim, canTweak, onCycleMalletStrike)
                if (malletPatch.instrument == MalletInstrument.VIBRAPHONE) {
                    val hz = malletPatch.motorSettingHz
                    val speed = if (hz == 0f) "OFF" else "%.1f Hz".format(Locale.ROOT, hz)
                    PadTimbreControl("[MOTOR $speed]", fg, dim, canTweak, { onCycleMalletMotor(false) })
                    PadTimbreControl("[DEPTH ${(malletPatch.motorSettingDepth * 100f).roundToInt()}%]", fg, dim, canTweak, { onCycleMalletMotor(true) })
                    val detune = if (malletPatch.refined) malletPatch.resonatorDetune else 1f
                    val cents = (1200 * kotlin.math.log2(detune)).roundToInt()
                    PadTimbreControl("[TUBE ${"%+d".format(Locale.ROOT, cents)}c]", fg, dim, canTweak, onCycleMalletTubeTuning)
                    val pedal = if (malletPedalOpen) "OPEN" else "DAMP"
                    PadTimbreControl("[PEDAL $pedal]", accent, accent, true, onToggleMalletPedal)
                }
                val buzzActive = malletPatch.buzzAmount > 0.02f
                val artActive = malletPatch.articulation != MalletArticulation.SINGLE
                if (malletPatch.instrument != MalletInstrument.CELESTA &&
                    malletPatch.instrument != MalletInstrument.MUSIC_BOX &&
                    malletPatch.instrument != MalletInstrument.VIBRAPHONE
                ) {
                    Text(
                        text = "[BUZZ: ${(malletPatch.buzzAmount * 100f).roundToInt()}%]",
                        color = if (buzzActive) accent else fg,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        modifier = Modifier
                            .border(1.dp, if (buzzActive) accent else dim)
                            .clickable(enabled = canTweak, onClick = onCycleMalletBuzz)
                            .padding(horizontal = 5.dp, vertical = 2.dp)
                    )
                }
                Text(
                    text = "[ART: ${malletPatch.articulation.shortLabel}]",
                    color = if (artActive) accent else fg,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    modifier = Modifier
                        .border(1.dp, if (artActive) accent else dim)
                        .clickable(enabled = canTweak, onClick = onCycleMalletArticulation)
                        .padding(horizontal = 5.dp, vertical = 2.dp)
                )
            }
        }
        val sfx2Patch = kitPad?.sfx2Patch
        if (sfx2Patch != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "[VOICE: ${sfx2Patch.voice.defaultLabel}]",
                    color = accent,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    modifier = Modifier
                        .border(1.dp, accent)
                        .clickable(enabled = canTweak, onClick = onCycleSfx2Voice)
                        .padding(horizontal = 5.dp, vertical = 2.dp)
                )
                Text(
                    text = "[MODE: V${(sfx2Patch.seed and 3) + 1}]",
                    color = fg,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    modifier = Modifier
                        .border(1.dp, dim)
                        .clickable(enabled = canTweak, onClick = onCycleSfx2Variant)
                        .padding(horizontal = 5.dp, vertical = 2.dp)
                )
            }
        }
        val vintagePatch = kitPad?.vintageDrumPatch
        if (vintagePatch != null) {
            val vInfo = VintageDrumSynth.presetInfo(vintagePatch.presetId)
            val styleTag = VintageDrumSynth.STYLE_LABELS.getOrElse(vintagePatch.modernStyle) { "ORIG" }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "[VOX: ${vInfo.padLabel}]",
                    color = accent,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    modifier = Modifier
                        .border(1.dp, accent)
                        .clickable(enabled = canTweak, onClick = onCycleVintagePreset)
                        .padding(horizontal = 5.dp, vertical = 2.dp)
                )
                Text(
                    text = if (vintagePatch.modernMode) "[MOD]" else "[ORIG]",
                    color = if (vintagePatch.modernMode) accent else fg,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    modifier = Modifier
                        .border(1.dp, if (vintagePatch.modernMode) accent else dim)
                        .clickable(enabled = canTweak, onClick = onToggleVintageMode)
                        .padding(horizontal = 5.dp, vertical = 2.dp)
                )
                Text(
                    text = "[STY: $styleTag]",
                    color = if (vintagePatch.modernStyle > 0) accent else fg,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    modifier = Modifier
                        .border(1.dp, if (vintagePatch.modernStyle > 0) accent else dim)
                        .clickable(enabled = canTweak, onClick = onCycleVintageStyle)
                        .padding(horizontal = 5.dp, vertical = 2.dp)
                )
                Text(
                    text = "[REV]",
                    color = if (vintagePatch.reverse) accent else dim,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    modifier = Modifier
                        .border(1.dp, if (vintagePatch.reverse) accent else dim)
                        .clickable(enabled = canTweak, onClick = onToggleVintageReverse)
                        .padding(horizontal = 5.dp, vertical = 2.dp)
                )
            }
        }
        val isSfx2Pad = kitPad?.sfx2Patch != null || (kitPad == null && state.isSfx2Tab)
        val isMalletPad = kitPad?.malletPatch != null || (kitPad == null && state.isMalletTab)
        val hasSidFilter = chipPatch?.sid6581 == true
        val hasApuNoiseControl = isRegisterApu && !hasSidFilter && chipPatch?.waveform == ChipWaveform.HYBRID_TRI_LFSR
        val hasNoiseBlend = chipPatch?.hasRegisterNoiseBlend == true
        val hasPunchControl = !isRegisterApu || (chipPatch?.pokeyProgramVersion ?: 0) != 0
        val pitchLabel = if (isRegisterApu && chipPatch?.waveform?.isNoiseOnly == true) "NCLK" else "PIT"
        val toneLabel = when {
            hasSidFilter -> "CUT"
            hasApuNoiseControl -> "NCLK"
            else -> "TON"
        }
        val drvLabel = when {
            hasNoiseBlend -> "MIX"
            isSfx2Pad -> "MOD"
            else -> "DRV"
        }
        val drvStep = if (hasNoiseBlend) 0.05f else 0.12f
        val pncLabel = when {
            isSfx2Pad -> "DPT"
            isMalletPad -> "HRD"
            else -> "PNC"
        }
        if (isLandscape) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TweakStepGroup(pitchLabel, tweakVals.pit, fg, dim, accent, Modifier.weight(1f), enabled = canTweak, onMinus = { onTweak(-1f, 1f, 1f, 0f, 0f, 0f) }, onPlus = { onTweak(1f, 1f, 1f, 0f, 0f, 0f) })
                TweakStepGroup("DEC", tweakVals.dec, fg, dim, accent, Modifier.weight(1f), enabled = canTweak, onMinus = { onTweak(0f, 0.80f, 1f, 0f, 0f, 0f) }, onPlus = { onTweak(0f, 1.25f, 1f, 0f, 0f, 0f) })
                if (!isRegisterApu || hasApuNoiseControl || hasSidFilter) TweakStepGroup(toneLabel, tweakVals.ton, fg, dim, accent, Modifier.weight(1f), enabled = canTweak, onMinus = { onTweak(0f, 1f, 0.78f, 0f, 0f, 0f) }, onPlus = { onTweak(0f, 1f, 1.28f, 0f, 0f, 0f) })
                if (!isRegisterApu || hasNoiseBlend) TweakStepGroup(drvLabel, tweakVals.drv, fg, dim, accent, Modifier.weight(1f), enabled = canTweak, onMinus = { onTweak(0f, 1f, 1f, -drvStep, 0f, 0f) }, onPlus = { onTweak(0f, 1f, 1f, drvStep, 0f, 0f) })
                if (hasPunchControl) TweakStepGroup(pncLabel, tweakVals.pnc, fg, dim, accent, Modifier.weight(1f), enabled = canTweak, onMinus = { onTweak(0f, 1f, 1f, 0f, -0.15f, 0f) }, onPlus = { onTweak(0f, 1f, 1f, 0f, 0.15f, 0f) })
                if (!isRegisterApu || hasSidFilter) TweakStepGroup("RES", tweakVals.res, fg, dim, accent, Modifier.weight(1f), enabled = canTweak, onMinus = { onTweak(0f, 1f, 1f, 0f, 0f, -0.35f) }, onPlus = { onTweak(0f, 1f, 1f, 0f, 0f, 0.35f) })
            }
        } else {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TweakStepGroup(pitchLabel, tweakVals.pit, fg, dim, accent, Modifier.weight(1f), enabled = canTweak, onMinus = { onTweak(-1f, 1f, 1f, 0f, 0f, 0f) }, onPlus = { onTweak(1f, 1f, 1f, 0f, 0f, 0f) })
                    TweakStepGroup("DEC", tweakVals.dec, fg, dim, accent, Modifier.weight(1f), enabled = canTweak, onMinus = { onTweak(0f, 0.80f, 1f, 0f, 0f, 0f) }, onPlus = { onTweak(0f, 1.25f, 1f, 0f, 0f, 0f) })
                    if (!isRegisterApu || hasApuNoiseControl || hasSidFilter) TweakStepGroup(toneLabel, tweakVals.ton, fg, dim, accent, Modifier.weight(1f), enabled = canTweak, onMinus = { onTweak(0f, 1f, 0.78f, 0f, 0f, 0f) }, onPlus = { onTweak(0f, 1f, 1.28f, 0f, 0f, 0f) })
                }
                if (hasPunchControl || hasNoiseBlend || hasSidFilter) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (!isRegisterApu || hasNoiseBlend) TweakStepGroup(drvLabel, tweakVals.drv, fg, dim, accent, Modifier.weight(1f), enabled = canTweak, onMinus = { onTweak(0f, 1f, 1f, -drvStep, 0f, 0f) }, onPlus = { onTweak(0f, 1f, 1f, drvStep, 0f, 0f) })
                        if (hasPunchControl) TweakStepGroup(pncLabel, tweakVals.pnc, fg, dim, accent, Modifier.weight(1f), enabled = canTweak, onMinus = { onTweak(0f, 1f, 1f, 0f, -0.15f, 0f) }, onPlus = { onTweak(0f, 1f, 1f, 0f, 0.15f, 0f) })
                        if (!isRegisterApu || hasSidFilter) TweakStepGroup("RES", tweakVals.res, fg, dim, accent, Modifier.weight(1f), enabled = canTweak, onMinus = { onTweak(0f, 1f, 1f, 0f, 0f, -0.35f) }, onPlus = { onTweak(0f, 1f, 1f, 0f, 0f, 0.35f) })
                    }
                }
            }
        }
    }
}

@Composable
private fun TweakStepGroup(
    label: String,
    value: String,
    fg: Color,
    dim: Color,
    accent: Color,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onMinus: () -> Unit,
    onPlus: () -> Unit
) {
    val controlColor = if (enabled) fg else dim.copy(alpha = 0.4f)
    val valueColor = if (enabled) accent else dim.copy(alpha = 0.4f)
    val latestMinus by rememberUpdatedState(onMinus)
    val latestPlus by rememberUpdatedState(onPlus)
    val scope = rememberCoroutineScope()
    Row(
        modifier = modifier
            .border(1.dp, if (enabled) dim else dim.copy(alpha = 0.4f))
            .padding(horizontal = 4.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            label,
            color = dim,
            fontFamily = FontFamily.Monospace,
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            softWrap = false
        )
        Row(
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "[-]",
                color = controlColor,
                fontFamily = FontFamily.Monospace,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier
                    .pointerInput(enabled) {
                        if (!enabled) return@pointerInput
                        detectTapGestures(
                            onPress = { _ ->
                                latestMinus()
                                val job = scope.launch {
                                    kotlinx.coroutines.delay(340)
                                    while (true) {
                                        latestMinus()
                                        kotlinx.coroutines.delay(95)
                                    }
                                }
                                try {
                                    tryAwaitRelease()
                                } finally {
                                    job.cancel()
                                }
                            }
                        )
                    }
                    .padding(horizontal = 5.dp, vertical = 3.dp)
            )
            Text(
                value,
                color = valueColor,
                fontFamily = FontFamily.Monospace,
                fontSize = 8.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                softWrap = false
            )
            Text(
                "[+]",
                color = controlColor,
                fontFamily = FontFamily.Monospace,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier
                    .pointerInput(enabled) {
                        if (!enabled) return@pointerInput
                        detectTapGestures(
                            onPress = { _ ->
                                latestPlus()
                                val job = scope.launch {
                                    kotlinx.coroutines.delay(340)
                                    while (true) {
                                        latestPlus()
                                        kotlinx.coroutines.delay(95)
                                    }
                                }
                                try {
                                    tryAwaitRelease()
                                } finally {
                                    job.cancel()
                                }
                            }
                        )
                    }
                    .padding(horizontal = 5.dp, vertical = 3.dp)
            )
        }
    }
}


@Composable
private fun FmPadTimbreControls(
    patch: FmDrumPatch, padIndex: Int, fg: Color, dim: Color, accent: Color,
    editable: Boolean, groovePlaying: Boolean, onToggleGroove: () -> Unit,
    onCycle: (FmPadParameter, Int) -> Unit
) {
    var operator by remember(padIndex) { mutableStateOf(1) }
    val shape = patch.operatorShape(operator)
    val algo = when (patch.algorithm) {
        FmAlgorithm.SERIAL_3_2_1 -> "SER"
        FmAlgorithm.PARALLEL_23_1 -> "PAR"
        FmAlgorithm.DUAL_CARRIER_1_2 -> "DUAL"
        FmAlgorithm.Y_BRANCH_3_TO_12 -> "Y"
        FmAlgorithm.RING_MOD_12_3 -> "RING"
    }
    val stages = if (patch.refined) patch.filterStages == 2 else patch.resonance > 1.65f || abs(patch.filterEnvSemi) > 8f
    fun value(v: Float): String = "%.2f".format(Locale.ROOT, v).trimEnd('0').trimEnd('.')
    Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        PadTimbreControl(if (groovePlaying) "[STOP]" else "[PLAY]", accent, accent, true, onToggleGroove)
        PadTimbreControl("[ALG $algo]", fg, dim, editable, { onCycle(FmPadParameter.ALGORITHM, operator) })
        PadTimbreControl("[LP ${if (stages) 24 else 12} dB]", fg, dim, editable, { onCycle(FmPadParameter.FILTER, operator) })
        PadTimbreControl("[OP $operator]", accent, accent, true, { operator = operator % 4 + 1 })
        val waveform = shape.waveform.label.substringBefore(" (").uppercase(Locale.ROOT)
        PadTimbreControl("[$waveform]", fg, dim, editable, { onCycle(FmPadParameter.WAVE, operator) })
        PadTimbreControl("[ATK ${value(shape.attackMs)}ms]", fg, dim, editable, { onCycle(FmPadParameter.ATTACK, operator) })
        PadTimbreControl("[END ${(shape.endLevel * 100f).roundToInt()}%]", fg, dim, editable, { onCycle(FmPadParameter.END, operator) })
        if (operator > 1) {
            val ratio = when (operator) { 2 -> patch.mod1Ratio; 3 -> patch.mod2Ratio; else -> patch.op4Ratio }
            val fixed = when (operator) { 2 -> patch.mod1FixedHz; 3 -> patch.mod2FixedHz; else -> patch.op4FixedHz }
            val index = when (operator) { 2 -> patch.mod1Index; 3 -> patch.mod2Index; else -> patch.op4Index }
            PadTimbreControl("[RATIO ×${value(ratio)}]", fg, dim, editable, { onCycle(FmPadParameter.RATIO, operator) })
            PadTimbreControl("[FIX ${if (fixed > 0f) "${fixed.roundToInt()}Hz" else "OFF"}]", fg, dim, editable, { onCycle(FmPadParameter.FIXED, operator) })
            PadTimbreControl("[IDX ${value(index)}]", fg, dim, editable, { onCycle(FmPadParameter.INDEX, operator) })
        }
        if (patch.voice == DrumVoice.SNARE) {
            PadTimbreControl("[SHELL ${((patch.snareShellGain ?: .66f) * 100).roundToInt()}%]", fg, dim, editable, { onCycle(FmPadParameter.SHELL, operator) })
            PadTimbreControl("[WIRES ${((patch.snareWireGain ?: 1f) * 100).roundToInt()}%]", fg, dim, editable, { onCycle(FmPadParameter.WIRES, operator) })
        }
    }
}

@Composable
private fun PadTimbreControl(label: String, color: Color, border: Color, enabled: Boolean, onClick: () -> Unit) {
    Text(
        text = label,
        color = color,
        fontFamily = FontFamily.Monospace,
        fontSize = 9.sp,
        fontWeight = FontWeight.Bold,
        maxLines = 1,
        modifier = Modifier
            .border(1.dp, border)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 5.dp, vertical = 2.dp)
    )
}
