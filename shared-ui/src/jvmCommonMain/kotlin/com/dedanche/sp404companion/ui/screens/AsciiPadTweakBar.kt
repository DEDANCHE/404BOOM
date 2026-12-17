package com.dedanche.sp404companion.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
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
import androidx.compose.ui.geometry.Size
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
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.Dp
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
import kotlin.math.ln
import kotlin.math.roundToInt

@Composable
fun AsciiPadTweakBar(
    state: GeneratorUiState,
    previewControls: @Composable () -> Unit,
    isLandscape: Boolean,
    panelWidth: Dp,
    fg: Color,
    bg: Color,
    dim: Color,
    accent: Color,
    onTweak: (pitchDeltaSemis: Float, decayMult: Float, toneMult: Float, driveDelta: Float, punchDelta: Float, resDelta: Float) -> Unit,
    onRerollPad: () -> Unit,
    onMutatePad: () -> Unit,
    onEngineParameter: (Int, Float) -> Unit = { _, _ -> },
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
    onCycleMalletInstrument: () -> Unit = {},
    onCycleMalletBuzz: () -> Unit = {},
    onCycleMalletArticulation: () -> Unit = {},
    onCycleMalletStrike: () -> Unit = {},
    onCycleMalletMotor: (Boolean) -> Unit = {},
    onCycleMalletTubeTuning: () -> Unit = {},
    malletPedalOpen: Boolean = true,
    onToggleMalletPedal: () -> Unit = {},
) {
    val idx = state.selectedPadIndex.coerceIn(0, 15)
    val slot = state.activePads.getOrNull(idx)
    val kitPad = slot?.kitPad
    val activePad = kitPad?.takeIf { !slot.isEmptyCollectorSlot() }
    val samplePatch = activePad?.vintageDrumPatch?.takeIf { it.isMachineVoice }
    val hasPad = activePad != null
    val (padName, telemetry, tweakVals) = remember(activePad) {
        if (activePad != null) {
            Triple(activePad.name.uppercase(), activePad.telemetrySummary(), activePad.tweakDisplayValues())
        } else {
            Triple("EMPTY", "EMPTY SLOT", TweakDisplayValues("---", "---", "---", "---", "---", "---"))
        }
    }
    val chipPatch = activePad?.chipPatch
    val isRegisterApu = chipPatch?.usesRegisterChip == true
    val isChoke = (activePad?.muteGroup ?: 0) > 0
    val canTweak = hasPad && !state.isExporting
    val disabledColor = dim.copy(alpha = 0.45f)
    val panelSize = when {
        isDesktopPlatform -> Modifier.fillMaxSize().verticalScroll(rememberScrollState())
        isLandscape -> Modifier.heightIn(max = 144.dp).verticalScroll(rememberScrollState())
        else -> Modifier
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, accent)
            .background(bg)
            .then(panelSize)
            .padding(
                horizontal = if (isDesktopPlatform) 12.dp else 8.dp,
                vertical = if (isDesktopPlatform) 10.dp else 6.dp
            ),
        verticalArrangement = Arrangement.spacedBy(if (isDesktopPlatform) 8.dp else 5.dp)
    ) {
        if (isDesktopPlatform) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "[TWK] PAD %02d: %s".format(Locale.ROOT, idx + 1, padName),
                    color = accent,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Box(Modifier.fillMaxWidth()) {
                    previewControls()
                }
                Text(
                    text = telemetry,
                    color = if (hasPad) fg else dim,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 14.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        } else {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    text = "[TWK] PAD %02d: %s".format(Locale.ROOT, idx + 1, padName),
                    color = accent,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
                    previewControls()
                }
                Text(
                    text = telemetry,
                    color = if (hasPad) fg else dim,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 10.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (samplePatch != null) {
            val vintageParameters = listOf(
                TweakParameter("PIT", tweakVals.pit,
                    { onTweak(-1f, 1f, 1f, 0f, 0f, 0f) },
                    { onTweak(1f, 1f, 1f, 0f, 0f, 0f) }),
                TweakParameter("DEC", tweakVals.dec,
                    { onTweak(0f, 0.8f, 1f, 0f, 0f, 0f) },
                    { onTweak(0f, 1.25f, 1f, 0f, 0f, 0f) }),
                TweakParameter("TON", tweakVals.ton,
                    { onTweak(0f, 1f, 0.8f, 0f, 0f, 0f) },
                    { onTweak(0f, 1f, 1.25f, 0f, 0f, 0f) }),
                TweakParameter("DRV", tweakVals.drv,
                    { onTweak(0f, 1f, 1f, -0.1f, 0f, 0f) },
                    { onTweak(0f, 1f, 1f, 0.1f, 0f, 0f) }),
                TweakParameter("PNC", tweakVals.pnc,
                    { onTweak(0f, 1f, 1f, 0f, -0.1f, 0f) },
                    { onTweak(0f, 1f, 1f, 0f, 0.1f, 0f) }),
                TweakParameter("RES", tweakVals.res,
                    { onTweak(0f, 1f, 1f, 0f, 0f, -0.1f) },
                    { onTweak(0f, 1f, 1f, 0f, 0f, 0.1f) })
            )
            if (isDesktopPlatform) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    for (parameter in vintageParameters) {
                        TweakSliderRow(
                            parameter = parameter,
                            fg = fg,
                            dim = dim,
                            accent = accent,
                            modifier = Modifier.fillMaxWidth().height(46.dp),
                            enabled = canTweak
                        )
                    }
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (parameter in vintageParameters) {
                        TweakSliderRow(
                            parameter = parameter,
                            fg = fg,
                            dim = dim,
                            accent = accent,
                            modifier = Modifier.fillMaxWidth().height(48.dp),
                            enabled = canTweak
                        )
                    }
                }
            }
            val showSampleToolbar = !state.isVintageDrumTab || (state.canUndoSelectedPad && canTweak)
            if (showSampleToolbar) {
                val sampleToolbarScroll = key(state.activeTab, idx) { rememberScrollState() }
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(sampleToolbarScroll),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (!state.isVintageDrumTab) {
                        val chokeColor = if (canTweak && isChoke) accent else dim
                        PadTimbreControl(
                            label = if (isChoke) "[MG${kitPad?.muteGroup}]" else "[FREE]",
                            color = if (!canTweak) disabledColor else if (isChoke) bg else fg,
                            border = if (canTweak) chokeColor else disabledColor,
                            enabled = canTweak,
                            onClick = onToggleMuteGroup,
                            fill = if (canTweak && isChoke) accent else Color.Transparent
                        )
                    }
                    if (!state.isPadsTab && !state.isVintageDrumTab) {
                        val red = if (bg.luminance() > 0.5f) Color(0xFFD32F2F) else Color(0xFFFF5252)
                        val rerollColor = if (canTweak) red else disabledColor
                        PadTimbreControl("[REROLL]", rerollColor, rerollColor, canTweak, onRerollPad)
                    }
                    if (state.canUndoSelectedPad && canTweak) {
                        val original = state.isAbComparingOriginal
                        PadTimbreControl(if (original) "[A*]" else "[A/B]", if (original) bg else accent,
                            accent, true, onToggleAbPad, fill = if (original) accent else Color.Transparent)
                        PadTimbreControl("[UND]", fg, dim, true, onUndoPad)
                    }
                }
            }
            return@Column
        }
        if (!hasPad && state.isVintageDrumTab) return@Column
        val toolbarScroll = key(state.activeTab, idx) { rememberScrollState() }
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(toolbarScroll),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val chokeColor = if (canTweak && isChoke) accent else dim
            PadTimbreControl(
                label = if (isChoke) "[MG${kitPad?.muteGroup}]" else "[FREE]",
                color = if (!canTweak) disabledColor else if (isChoke) bg else fg,
                border = if (canTweak) chokeColor else disabledColor,
                enabled = canTweak,
                onClick = onToggleMuteGroup,
                fill = if (canTweak && isChoke) accent else Color.Transparent
            )
            PadTimbreControl("[MUTATE]", if (canTweak) fg else disabledColor,
                if (canTweak) dim else disabledColor, canTweak, onMutatePad)
            if (!state.isPadsTab) {
                val red = if (bg.luminance() > 0.5f) Color(0xFFD32F2F) else Color(0xFFFF5252)
                val rerollColor = if (canTweak) red else disabledColor
                PadTimbreControl("[REROLL]", rerollColor, rerollColor, canTweak, onRerollPad)
            }
            val addPatch = activePad?.additivePatch
            if (addPatch != null) {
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
                        .padding(horizontal = 7.dp, vertical = 6.dp)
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
                        .padding(horizontal = 7.dp, vertical = 6.dp)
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
                        .padding(horizontal = 7.dp, vertical = 6.dp)
                )
            }
            if (chipPatch != null) {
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
                        .padding(horizontal = 7.dp, vertical = 6.dp)
                )
                Text(
                    text = when {
                        chipPatch.dmgApu -> "[DMG-01]"
                        chipPatch.megaDrivePsg -> "[MD PSG]"
                        chipPatch.sid6581 -> "[SID 6581]"
                        chipPatch.pokeyProgramVersion != 0 -> "[POKEY NTSC]"
                        chipPatch.nesExpansionProfile == NesExpansionProfile.VRC6 -> "[VRC6]"
                        chipPatch.nesExpansionProfile == NesExpansionProfile.VRC7 -> "[VRC7]"
                        chipPatch.nesExpansionProfile == NesExpansionProfile.MMC5 -> "[MMC5]"
                        chipPatch.nesExpansionProfile == NesExpansionProfile.NAMCO_163 -> "[NAMCO 163]"
                        chipPatch.nesExpansionProfile == NesExpansionProfile.SUNSOFT_5B -> "[SUNSOFT 5B]"
                        chipPatch.ay38910 -> "[AY-3-8910]"
                        chipPatch.huc6280 -> "[HuC6280]"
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
                        .padding(horizontal = 7.dp, vertical = 6.dp)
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
                        .padding(horizontal = 7.dp, vertical = 6.dp)
                )
            }
            activePad?.fmPatch?.let { patch ->
                FmPadTimbreControls(patch, idx, fg, dim, accent, canTweak, onCycleFm)
            }
            val malletPatch = activePad?.malletPatch
            if (malletPatch != null) {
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
                        .padding(horizontal = 7.dp, vertical = 6.dp)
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
                val buzzControlAvailable = malletPatch.buzzControlAvailable
                if (buzzControlAvailable) {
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
                            .padding(horizontal = 7.dp, vertical = 6.dp)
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
                        .padding(horizontal = 7.dp, vertical = 6.dp)
                )
            }
            if (state.canUndoSelectedPad && canTweak) {
                val original = state.isAbComparingOriginal
                PadTimbreControl(if (original) "[A*]" else "[A/B]", if (original) bg else accent,
                    accent, true, onToggleAbPad, fill = if (original) accent else Color.Transparent)
                PadTimbreControl("[UND]", fg, dim, true, onUndoPad)
            }
        }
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
            else -> "DRV"
        }
        val drvStep = if (hasNoiseBlend) 0.05f else 0.12f
        val pncLabel = when {
            isMalletPad -> "HRD"
            else -> "PNC"
        }
        val parameters = listOf(
            TweakParameter(pitchLabel, tweakVals.pit,
                { onTweak(-1f, 1f, 1f, 0f, 0f, 0f) }, { onTweak(1f, 1f, 1f, 0f, 0f, 0f) }),
            TweakParameter("DEC", tweakVals.dec,
                { onTweak(0f, 0.80f, 1f, 0f, 0f, 0f) }, { onTweak(0f, 1.25f, 1f, 0f, 0f, 0f) }),
            TweakParameter(toneLabel, tweakVals.ton,
                { onTweak(0f, 1f, 0.78f, 0f, 0f, 0f) }, { onTweak(0f, 1f, 1.28f, 0f, 0f, 0f) })
                .takeIf { !isRegisterApu || hasApuNoiseControl || hasSidFilter },
            TweakParameter(drvLabel, tweakVals.drv,
                { onTweak(0f, 1f, 1f, -drvStep, 0f, 0f) }, { onTweak(0f, 1f, 1f, drvStep, 0f, 0f) })
                .takeIf { !isRegisterApu || hasNoiseBlend },
            TweakParameter(pncLabel, tweakVals.pnc,
                { onTweak(0f, 1f, 1f, 0f, -0.15f, 0f) }, { onTweak(0f, 1f, 1f, 0f, 0.15f, 0f) })
                .takeIf { hasPunchControl },
            TweakParameter("RES", tweakVals.res,
                { onTweak(0f, 1f, 1f, 0f, 0f, -0.35f) }, { onTweak(0f, 1f, 1f, 0f, 0f, 0.35f) })
                .takeIf { !isRegisterApu || hasSidFilter }
        )
        val kind = EngineTweakRegistry.profile(activePad)
        val engineLabelsAndValues = EngineTweakRegistry.parameters(kind).mapIndexed { index, definition ->
            definition.label to EngineTweakRegistry.format(activePad, index)
        }
        val parameter12 = listOf(
            TweakParameter(pitchLabel, tweakVals.pit,
                { onTweak(-1f, 1f, 1f, 0f, 0f, 0f) },
                { onTweak(1f, 1f, 1f, 0f, 0f, 0f) }),
            TweakParameter("DEC", tweakVals.dec,
                { onTweak(0f, 0.80f, 1f, 0f, 0f, 0f) },
                { onTweak(0f, 1.25f, 1f, 0f, 0f, 0f) }),
            TweakParameter(toneLabel, tweakVals.ton,
                { onTweak(0f, 1f, 0.78f, 0f, 0f, 0f) },
                { onTweak(0f, 1f, 1.28f, 0f, 0f, 0f) })
        ) + engineLabelsAndValues.mapIndexed { index, (label, value) ->
            TweakParameter(label, value,
                { onEngineParameter(index, -0.12f) },
                { onEngineParameter(index, 0.12f) },
                EngineTweakRegistry.normalized(activePad, index))
        }
        val displayedParameters = if (kind == EngineTweakKind.VINTAGE) {
            parameters.filterNotNull().take(6)
        } else parameter12
        Column(verticalArrangement = Arrangement.spacedBy(if (isDesktopPlatform) 8.dp else 6.dp)) {
            for (parameter in displayedParameters) {
                TweakSliderRow(
                    parameter = parameter,
                    fg = fg,
                    dim = dim,
                    accent = accent,
                    modifier = Modifier.fillMaxWidth().height(if (isDesktopPlatform) 46.dp else 48.dp),
                    enabled = canTweak
                )
            }
        }
    }
}

private fun estimateNormalizedTweakValue(label: String, raw: String): Float {
    val clean = raw.trim().lowercase()
    if (clean.isEmpty() || clean == "---") return 0.5f
    val numeric = Regex("[-+]?\\d+(?:\\.\\d+)?").find(clean)?.value?.toFloatOrNull() ?: return 0.5f
    return when {
        clean.endsWith("%") -> (numeric / 100f).coerceIn(0f, 1f)
        clean.endsWith("k") -> {
            val hz = (numeric * 1000f).coerceIn(200f, 16000f)
            ((ln(hz) - ln(200f)) / (ln(16000f) - ln(200f))).coerceIn(0f, 1f)
        }
        clean.endsWith("ms") || label == "DEC" -> {
            val ms = numeric.coerceIn(20f, 4000f)
            ((ln(ms) - ln(20f)) / (ln(4000f) - ln(20f))).coerceIn(0f, 1f)
        }
        label == "RES" -> (numeric / 10f).coerceIn(0f, 1f)
        label == "PIT" || label == "NCLK" -> {
            if (clean.startsWith("+") || clean.startsWith("-")) {
                ((numeric + 12f) / 24f).coerceIn(0f, 1f)
            } else {
                val hz = numeric.coerceIn(30f, 2000f)
                ((ln(hz) - ln(30f)) / (ln(2000f) - ln(30f))).coerceIn(0f, 1f)
            }
        }
        else -> (numeric / 100f).coerceIn(0f, 1f)
    }
}

@Composable
private fun TweakSliderRow(
    parameter: TweakParameter,
    fg: Color,
    dim: Color,
    accent: Color,
    modifier: Modifier,
    enabled: Boolean
) {
    val controlColor = if (enabled) fg else dim.copy(alpha = 0.4f)
    val valueColor = if (enabled) accent else controlColor
    val normalized = parameter.normalized
    ?: remember(parameter.label, parameter.value) {
        estimateNormalizedTweakValue(parameter.label, parameter.value)
    }
    val latestMinus by rememberUpdatedState(parameter.minus)
    val latestPlus by rememberUpdatedState(parameter.plus)
    val latestNorm by rememberUpdatedState(normalized)
    val density = LocalDensity.current
    val stepPx = remember(density) { with(density) { 14.dp.toPx() } }

    Row(
        modifier = modifier
            .border(1.dp, if (enabled) dim else controlColor)
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = parameter.label,
            color = dim,
            fontFamily = FontFamily.Monospace,
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.width(52.dp)
        )
        TweakStepButton("[-]", "${parameter.label} −", controlColor, enabled, Modifier.widthIn(min = 36.dp), parameter.minus)
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .padding(horizontal = 6.dp)
                .then(
                    if (enabled) {
                        Modifier
                            .pointerInput(parameter.label) {
                                detectTapGestures { offset ->
                                    val target = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                                    if (target >= latestNorm) latestPlus() else latestMinus()
                                }
                            }
                            .pointerInput(parameter.label) {
                                var accum = 0f
                                detectHorizontalDragGestures(
                                    onDragStart = { accum = 0f },
                                    onDragEnd = { accum = 0f },
                                    onDragCancel = { accum = 0f },
                                    onHorizontalDrag = { change, dragAmount ->
                                        change.consume()
                                        accum += dragAmount
                                        while (accum >= stepPx) {
                                            latestPlus()
                                            accum -= stepPx
                                        }
                                        while (accum <= -stepPx) {
                                            latestMinus()
                                            accum += stepPx
                                        }
                                    }
                                )
                            }
                    } else Modifier
                ),
            contentAlignment = Alignment.Center
        ) {
            Canvas(Modifier.fillMaxWidth().height(18.dp)) {
                val trackH = 6.dp.toPx()
                val trackY = (size.height - trackH) / 2f
                drawRect(
                    color = dim.copy(alpha = if (enabled) 0.35f else 0.18f),
                    topLeft = Offset(0f, trackY),
                    size = Size(size.width, trackH)
                )
                val fillW = (size.width * normalized).coerceIn(0f, size.width)
                drawRect(
                    color = valueColor,
                    topLeft = Offset(0f, trackY),
                    size = Size(fillW, trackH)
                )
                val thumbW = 10.dp.toPx()
                val thumbX = (fillW - thumbW / 2f).coerceIn(0f, (size.width - thumbW).coerceAtLeast(0f))
                drawRect(
                    color = if (enabled) fg else controlColor,
                    topLeft = Offset(thumbX, 0f),
                    size = Size(thumbW, size.height)
                )
            }
        }
        TweakStepButton("[+]", "${parameter.label} +", controlColor, enabled, Modifier.widthIn(min = 36.dp), parameter.plus)
        Text(
            text = parameter.value,
            color = valueColor,
            fontFamily = FontFamily.Monospace,
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.End,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.width(68.dp)
        )
    }
}

private data class TweakParameter(
    val label: String,
    val value: String,
    val minus: () -> Unit,
    val plus: () -> Unit,
    val normalized: Float? = null
)

@Composable
private fun TweakStepGroup(
    parameter: TweakParameter,
    fg: Color,
    dim: Color,
    accent: Color,
    modifier: Modifier,
    enabled: Boolean
) {
    val controlColor = if (enabled) fg else dim.copy(alpha = 0.4f)
    val valueColor = if (enabled) accent else controlColor
    Row(
        modifier = modifier.border(1.dp, if (enabled) dim else controlColor).padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(parameter.label, color = dim, fontFamily = FontFamily.Monospace,
            fontSize = 9.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
        Spacer(Modifier.width(2.dp))
        TweakStepButton("[-]", "${parameter.label} −", controlColor, enabled, Modifier.widthIn(min = 26.dp), parameter.minus)
        Text(parameter.value, color = valueColor, fontFamily = FontFamily.Monospace,
            fontSize = 10.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
            maxLines = 1, softWrap = false, modifier = Modifier.weight(1f))
        TweakStepButton("[+]", "${parameter.label} +", controlColor, enabled, Modifier.widthIn(min = 26.dp), parameter.plus)
    }
}

@Composable
private fun TweakStepButton(
    label: String, actionLabel: String, color: Color, enabled: Boolean, modifier: Modifier, onStep: () -> Unit
) {
    val latestStep by rememberUpdatedState(onStep)
    val scope = rememberCoroutineScope()
    val gestures = if (enabled) Modifier
        .semantics { onClick(label = actionLabel) { latestStep(); true } }
        .pointerInput(Unit) {
            detectTapGestures(onPress = {
                latestStep()
                val job = scope.launch {
                    delay(340)
                    while (true) {
                        latestStep()
                        delay(95)
                    }
                }
                try {
                    tryAwaitRelease()
                } finally {
                    job.cancel()
                }
            })
        } else Modifier
    Box(
        modifier = modifier.then(gestures).heightIn(min = if (isDesktopPlatform) 36.dp else 26.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(label, color = color, fontFamily = FontFamily.Monospace,
            fontSize = if (isDesktopPlatform) 16.sp else 11.sp, fontWeight = FontWeight.Bold, maxLines = 1)
    }
}


@Composable
private fun FmPadTimbreControls(
    patch: FmDrumPatch, padIndex: Int, fg: Color, dim: Color, accent: Color,
    editable: Boolean,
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

@Composable
private fun PadTimbreControl(
    label: String, color: Color, border: Color, enabled: Boolean, onClick: () -> Unit,
    fill: Color = Color.Transparent
) {
    Text(
        text = label,
        color = color,
        fontFamily = FontFamily.Monospace,
        fontSize = if (isDesktopPlatform) 13.sp else 9.sp,
        fontWeight = FontWeight.Bold,
        maxLines = 1,
        modifier = Modifier
            .border(1.dp, border)
            .background(fill)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(
                horizontal = if (isDesktopPlatform) 10.dp else 7.dp,
                vertical = if (isDesktopPlatform) 7.dp else 6.dp
            )
    )
}
