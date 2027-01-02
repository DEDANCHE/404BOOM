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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.foundation.ScrollState
import androidx.compose.ui.geometry.CornerRadius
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

@OptIn(ExperimentalLayoutApi::class)
@Composable

fun AsciiPadTweakBar(
    state: GeneratorUiState,
    original: com.dedanche.sp404companion.core.audio.KitPad?,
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
    onSetKnob: (String, Float) -> Unit = { _, _ -> },
    onToggleMuteGroup: () -> Unit,
    onToggleAbPad: () -> Unit = {},
    onPerformance: () -> Unit = {},
    onUndoPad: () -> Unit = {},
    onRedoPad: () -> Unit = {},
    onCycleMutateIntensity: () -> Unit = {},
    onCycleMutationTarget: () -> Unit = {},
    onSaveBankSnapshot: (Boolean) -> Unit = {},
    onToggleBankAB: () -> Unit = {},
    onCycleAddMode: () -> Unit = {},
    onCycleAddFormant: () -> Unit = {},
    onCycleAddOddEven: () -> Unit = {},
    onCycleChipWaveform: () -> Unit = {},
    onCycleChipBitDepth: () -> Unit = {},
    onCycleChipClockMode: () -> Unit = {},
    onCycleFm: (FmPadParameter, Int) -> Unit = { _, _ -> },
    onCycleHybrid: (HybridCycleTarget) -> Unit = {},
    onCycleMalletInstrument: () -> Unit = {},
    onCycleMalletMaterial: () -> Unit = {},
    onDampMallet: () -> Unit = {},
    onCycleMalletBuzz: () -> Unit = {},
    onCycleMalletArticulation: () -> Unit = {},
    onCycleMalletStage: () -> Unit = {},
    onCycleMalletGliss: () -> Unit = {},
    onCycleMalletStrike: () -> Unit = {},
    onCycleMalletMotor: (Boolean) -> Unit = {},
    onCycleMalletTubeTuning: () -> Unit = {},
    malletPedalOpen: Boolean = true,
    onToggleMalletPedal: () -> Unit = {},
    onChromaticToCollector: () -> Unit = {},
    onChromaticToZip: () -> Unit = {},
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
    val panelSize = if (isDesktopPlatform) {
        Modifier.fillMaxSize().panelScroll(key(state.activeTab, idx) { rememberScrollState() }, accent)
    } else {
        Modifier.fillMaxSize().verticalScroll(key(state.activeTab, idx) { rememberScrollState() })
    }
    val tr = LocalTrManagerSurface.current
    val panelContainerMod = if (tr != null) {
        val shape = RoundedCornerShape(7.dp)
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(
                Brush.verticalGradient(
                    0f to tr.panelHigh,
                    0.07f to tr.panel,
                    1f to tr.panelLow
                )
            )
            .border(1.dp, tr.border, shape)
            .then(panelSize)
            .padding(horizontal = 12.dp, vertical = 10.dp)
    } else {
        Modifier
            .fillMaxWidth()
            .border(1.dp, accent)
            .background(bg)
            .then(panelSize)
            .padding(
                horizontal = if (isDesktopPlatform) 12.dp else 8.dp,
                vertical = if (isDesktopPlatform) 10.dp else 6.dp
            )
    }
    Column(
        modifier = panelContainerMod,
        verticalArrangement = Arrangement.spacedBy(if (isDesktopPlatform) 8.dp else 5.dp)
    ) {
        if (isDesktopPlatform) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = if (tr != null) "TWK · PAD %02d — %s".format(Locale.ROOT, idx + 1, padName)
                        else "[TWK] PAD %02d: %s".format(Locale.ROOT, idx + 1, padName),
                    color = tr?.text ?: accent,
                    fontFamily = if (tr != null) FontFamily.SansSerif else FontFamily.Monospace,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Box(Modifier.fillMaxWidth()) {
                    previewControls()
                }
                val telemetryShape = RoundedCornerShape(4.dp)
                Text(
                    text = telemetry,
                    color = if (hasPad) (tr?.signal ?: fg) else (tr?.muted ?: dim),
                    fontFamily = FontFamily.Monospace,
                    fontSize = 13.sp,
                    fontWeight = if (tr != null) FontWeight.Bold else FontWeight.Normal,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = if (tr != null) {
                        Modifier
                            .fillMaxWidth()
                            .clip(telemetryShape)
                            .background(tr.screen)
                            .border(1.dp, tr.border, telemetryShape)
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    } else Modifier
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
        if (samplePatch != null && activePad != null) {
            val vintageKnobParameters = remember(activePad, original, state.activeTab, idx) {
                SynthKnobBank.knobsForPad(activePad).map { spec ->
                    val norm = SynthKnobBank.readNormalized(activePad, spec)
                    val step = if ((spec.isInt || spec.isNote) && spec.max > spec.min) {
                        1f / (spec.max - spec.min)
                    } else 0.01f
                    val zeroNorm = if (spec.bipolar && spec.max > spec.min) {
                        ((0f - spec.min) / (spec.max - spec.min)).coerceIn(0f, 1f)
                    } else 0f
                    TweakParameter(
                        label = spec.label,
                        value = formatDesktopKnobValue(norm, spec),
                        minus = { onSetKnob(spec.id, (norm - step).coerceIn(0f, 1f)) },
                        plus = { onSetKnob(spec.id, (norm + step).coerceIn(0f, 1f)) },
                        normalized = norm,
                        bipolar = spec.bipolar,
                        zeroNormalized = zeroNorm,
                        resetNormalized = SynthKnobBank.readNormalized(original ?: activePad, spec),
                        stepNormalized = step,
                        onSetNormalized = { target -> onSetKnob(spec.id, target.coerceIn(0f, 1f)) },
                        formatPreview = { n -> formatDesktopKnobValue(n, spec) },
                        stateKey = "${state.activeTab}:${idx}:${spec.id}:${spec.label}"
                    )
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(if (isDesktopPlatform) 5.dp else 4.dp)) {
                for (parameter in vintageKnobParameters) {
                    TweakSliderRow(
                        parameter = parameter,
                        fg = fg,
                        dim = dim,
                        accent = accent,
                        modifier = Modifier.fillMaxWidth().height(if (isDesktopPlatform) 32.dp else 34.dp),
                        enabled = canTweak
                    )
                }
            }
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                val trSurface = LocalTrManagerSurface.current
                val activeToggleStyle = resolveTrButtonStyle(trSurface, accent, bg, enabled = true, active = true)
                if (!state.isVintageDrumTab) {
                    val chokeColor = if (canTweak && isChoke) accent else dim
                    PadTimbreControl(
                        label = if (isChoke) "[MG${kitPad?.muteGroup}]" else "[FREE]",
                        color = if (!canTweak) disabledColor else if (isChoke) activeToggleStyle.content else fg,
                        border = if (canTweak) chokeColor else disabledColor,
                        enabled = canTweak,
                        onClick = onToggleMuteGroup,
                        fill = if (canTweak && isChoke) activeToggleStyle.fill else Color.Transparent
                    )
                }
                if (!state.isPadsTab && !state.isVintageDrumTab) {
                    val red = if (bg.luminance() > 0.5f) Color(0xFFD32F2F) else Color(0xFFFF5252)
                    val rerollColor = if (canTweak) red else disabledColor
                    PadTimbreControl("[REROLL]", rerollColor, rerollColor, canTweak, onRerollPad)
                }
                PadTimbreControl("[MIDI · A/B]", if (canTweak) fg else disabledColor, if (canTweak) accent else disabledColor, canTweak, onPerformance)
                if (state.canUndoSelectedPad && canTweak) {
                    val original = state.isAbComparingOriginal
                    PadTimbreControl(if (original) "[PAD A*]" else "[PAD A/B]", if (original) activeToggleStyle.content else accent,
                        accent, true, onToggleAbPad, fill = if (original) activeToggleStyle.fill else Color.Transparent)
                    PadTimbreControl("[UND]", fg, dim, true, onUndoPad)
                }
                if (state.canRedoSelectedPad && canTweak) {
                    PadTimbreControl("[RDO]", fg, accent, true, onRedoPad)
                }
                PadTimbreControl(
                    label = if (state.hasBankSnapshotA) "[+A*]" else "[+A]",
                    color = if (state.hasBankSnapshotA && !state.isBankSnapshotShowingB) activeToggleStyle.content else fg,
                    border = if (state.hasBankSnapshotA) accent else dim,
                    enabled = !state.isExporting,
                    onClick = { onSaveBankSnapshot(false) },
                    fill = if (state.hasBankSnapshotA && !state.isBankSnapshotShowingB) activeToggleStyle.fill else Color.Transparent
                )
                PadTimbreControl(
                    label = if (state.hasBankSnapshotB) "[+B*]" else "[+B]",
                    color = if (state.hasBankSnapshotB && state.isBankSnapshotShowingB) activeToggleStyle.content else fg,
                    border = if (state.hasBankSnapshotB) accent else dim,
                    enabled = !state.isExporting,
                    onClick = { onSaveBankSnapshot(true) },
                    fill = if (state.hasBankSnapshotB && state.isBankSnapshotShowingB) activeToggleStyle.fill else Color.Transparent
                )
                if (state.hasBankSnapshotA || state.hasBankSnapshotB) {
                    val bankLabel = if (state.isBankSnapshotShowingB) "[BNK B/A]" else "[BNK A/B]"
                    PadTimbreControl(bankLabel, accent, accent, !state.isExporting, onToggleBankAB)
                }
            }
            return@Column
        }
        if (!hasPad && state.isVintageDrumTab) return@Column
        val isMalletPad = kitPad?.malletPatch != null || (kitPad == null && state.isMalletTab)
        val hasSidFilter = chipPatch?.sid6581 == true || chipPatch?.sid8580 == true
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
        // Unify [TWK] sliders on SynthKnobBank across both Android and Desktop (including [OLD]).
        val knobSpecs = remember(activePad) {
            if (activePad != null && SynthKnobBank.supportsPad(activePad)) {
                SynthKnobBank.knobsForPad(activePad)
            } else emptyList()
        }
        val displayedParameters = when {
            knobSpecs.isNotEmpty() && activePad != null -> knobSpecs.map { spec ->
                val norm = SynthKnobBank.readNormalized(activePad, spec)
                val step = if ((spec.isInt || spec.isNote) && spec.max > spec.min) {
                    1f / (spec.max - spec.min)
                } else 0.01f
                val zeroNorm = if (spec.bipolar && spec.max > spec.min) {
                    ((0f - spec.min) / (spec.max - spec.min)).coerceIn(0f, 1f)
                } else 0f
                TweakParameter(
                    label = (if (spec.id in state.mutationLocks[state.activeUndoKey].orEmpty()) "L " else "") +
                        (SynthKnobBank.pitchNote(norm, spec) ?: spec.label),
                    value = formatDesktopKnobValue(norm, spec),
                    minus = { onSetKnob(spec.id, (norm - step).coerceIn(0f, 1f)) },
                    plus = { onSetKnob(spec.id, (norm + step).coerceIn(0f, 1f)) },
                    normalized = norm,
                    bipolar = spec.bipolar,
                    zeroNormalized = zeroNorm,
                        resetNormalized = SynthKnobBank.readNormalized(original ?: activePad, spec),
                    stepNormalized = step,
                    onSetNormalized = { target -> onSetKnob(spec.id, target.coerceIn(0f, 1f)) },
                    formatPreview = { n -> formatDesktopKnobValue(n, spec) },
                    stateKey = "${state.activeTab}:${idx}:${spec.id}:${spec.label}"
                )
            }
            kind == EngineTweakKind.VINTAGE -> parameters.filterNotNull().take(6)
            else -> {
                val engineLabelsAndValues = EngineTweakRegistry.parameters(kind).mapIndexed { index, definition ->
                    definition.label to EngineTweakRegistry.format(activePad, index)
                }
                listOf(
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
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(if (isDesktopPlatform) 5.dp else 4.dp)) {
            for (parameter in displayedParameters) {
                val mlt = activePad?.malletPatch
                val rowEnabled = canTweak &&
                    !(parameter.stateKey?.contains(":mlt.motor:") == true && mlt?.articulation == MalletArticulation.DEAD_STROKE) &&
                    !(parameter.stateKey?.contains(":mlt.mdep:") == true && (mlt?.motorHz ?: 0f) <= 0f)
                TweakSliderRow(
                    parameter = parameter,
                    fg = fg,
                    dim = dim,
                    accent = accent,
                    modifier = Modifier.fillMaxWidth().height(if (isDesktopPlatform) 32.dp else 34.dp),
                    enabled = rowEnabled
                )
            }
        }
        val addPatch = activePad?.additivePatch
        val malletPatch = activePad?.malletPatch
        val hasEngineTimbre = addPatch != null || chipPatch != null || activePad?.fmPatch != null ||
            activePad?.hybridPatch != null || malletPatch != null
        if (hasEngineTimbre) {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (addPatch != null) {
                    PadTimbreControl("[SPEC: ${addPatch.spectralMode.label.uppercase()}]",
                        if (canTweak) accent else disabledColor, if (canTweak) accent else disabledColor, canTweak, onCycleAddMode)
                    PadTimbreControl("[FRM: ${(addPatch.formantDepth * 100f).roundToInt()}%]",
                        if (canTweak) fg else disabledColor, if (canTweak) dim else disabledColor, canTweak, onCycleAddFormant)
                    val oddTag = when {
                        addPatch.oddEvenBalance < -0.3f -> "ODD"
                        addPatch.oddEvenBalance > 0.3f -> "EVEN"
                        else -> "BAL"
                    }
                    PadTimbreControl("[HARM: $oddTag]",
                        if (canTweak) fg else disabledColor, if (canTweak) dim else disabledColor, canTweak, onCycleAddOddEven)
                }
                if (chipPatch != null) {
                    PadTimbreControl("[WAVE: ${chipWaveformTag(chipPatch)}]",
                        if (canTweak) accent else disabledColor, if (canTweak) accent else disabledColor, canTweak, onCycleChipWaveform)
                    val chipBadge = when {
                        chipPatch.dmgApu -> "[DMG-01]"
                        chipPatch.megaDrivePsg -> "[MD PSG]"
                        chipPatch.sid6581 -> "[SID 6581]"
                        chipPatch.sid8580 -> "[SID 8580]"
                        chipPatch.saa1099 -> "[SAA1099]"
                        chipPatch.amigaPaula -> "[PAULA 8B]"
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
                    }
                    PadTimbreControl(
                        label = chipBadge,
                        color = if (!canTweak || isRegisterApu) disabledColor else fg,
                        border = if (!canTweak || isRegisterApu) disabledColor else dim,
                        enabled = canTweak && !isRegisterApu,
                        onClick = onCycleChipBitDepth
                    )
                    if (!isRegisterApu) {
                        PadTimbreControl(
                            label = "[CLK: ${chipClockModeTag(chipPatch)}]",
                            color = if (!canTweak) disabledColor else if (chipPatch.sidNonlinearFilter) accent else fg,
                            border = if (!canTweak) disabledColor else if (chipPatch.sidNonlinearFilter) accent else dim,
                            enabled = canTweak,
                            onClick = onCycleChipClockMode
                        )
                    }
                }
                activePad?.fmPatch?.let { patch ->
                    FmPadTimbreControls(patch, idx, fg, dim, accent, canTweak, onCycleFm)
                }
                activePad?.hybridPatch?.let { hyb ->
                    val bodyTag = when (hyb.bodyMode) {
                        HybridBodyMode.VA_SINE -> "SIN"
                        HybridBodyMode.VA_TRI -> "TRI"
                        HybridBodyMode.VA_SAW -> "SAW"
                        HybridBodyMode.MODAL_COMB -> "MOD"
                        HybridBodyMode.SUB_FOLD -> "FLD"
                    }
                    val atkTag = when (hyb.transientMode) {
                        HybridTransientMode.FM_2OP -> "FM2"
                        HybridTransientMode.HP_CLICK -> "CLK"
                        HybridTransientMode.NOISE_SNAP -> "SNP"
                        HybridTransientMode.CHIRP_ZAP -> "ZAP"
                    }
                    val noiseTag = hyb.noiseMode.tag
                    hyb.strokes.getOrNull(hyb.stroke)?.let { label ->
                        PadTimbreControl("[$label]", accent, accent, canTweak, onClick = { onCycleHybrid(HybridCycleTarget.STROKE) })
                    }
                    if (hyb.voice == DrumVoice.SNARE) {
                        val tension = ((hyb.modalQ - 8f) / 32f).coerceIn(0f, 1f)
                        PadTimbreControl("[WIRE ${(tension * 100).roundToInt()}%]", fg, dim, canTweak, onClick = { onCycleHybrid(HybridCycleTarget.WIRE) })
                        PadTimbreControl("[DEPTH ${(hyb.combMix * 100).roundToInt()}%]", fg, dim, canTweak, onClick = { onCycleHybrid(HybridCycleTarget.DEPTH) })
                    }
                    PadTimbreControl("[BODY: $bodyTag]", accent, accent, canTweak, onClick = { onCycleHybrid(HybridCycleTarget.BODY) })
                    PadTimbreControl("[ATK: $atkTag]", fg, dim, canTweak, onClick = { onCycleHybrid(HybridCycleTarget.TRANSIENT) })
                    PadTimbreControl("[NOISE: $noiseTag]", fg, dim, canTweak, onClick = { onCycleHybrid(HybridCycleTarget.NOISE) })
                    PadTimbreControl("[FLT: ${hyb.filterMode.name}]", fg, dim, canTweak, onClick = { onCycleHybrid(HybridCycleTarget.FILTER) })
                    val fEnvSt = hyb.filterEnvSemi.roundToInt()
                    val fEnvLabel = if (fEnvSt > 0) "+${fEnvSt}st" else "${fEnvSt}st"
                    PadTimbreControl("[FENV $fEnvLabel]", fg, dim, canTweak, onClick = { onCycleHybrid(HybridCycleTarget.FILTER_ENV) })
                    val clkK = (hyb.sampleRateReductionHz / 1000f).roundToInt()
                    PadTimbreControl("[CLK ${clkK}K]", fg, dim, canTweak, onClick = { onCycleHybrid(HybridCycleTarget.CLOCK) })
                    PadTimbreControl("[DENS ${(hyb.density * 100).roundToInt()}%]", fg, dim, canTweak, onClick = { onCycleHybrid(HybridCycleTarget.DENSITY) })
                    PadTimbreControl("[ROUGH ${(hyb.roughness * 100).roundToInt()}%]", fg, dim, canTweak, onClick = { onCycleHybrid(HybridCycleTarget.ROUGHNESS) })
                }
                if (malletPatch != null) {
                    PadTimbreControl("[INST: ${malletPatch.instrument.label.uppercase()}]",
                        if (canTweak) accent else disabledColor, if (canTweak) accent else disabledColor, canTweak, onCycleMalletInstrument)
                    PadTimbreControl("[MAT: ${malletPatch.material.label}]",
                        if (canTweak) fg else disabledColor, if (canTweak) dim else disabledColor, canTweak, onCycleMalletMaterial)
                    PadTimbreControl("[DAMP]", fg, dim, true, onDampMallet)
                    PadTimbreControl("[POS ${(malletPatch.strikePosition * 100f).roundToInt()}%]",
                        if (canTweak) fg else disabledColor, if (canTweak) dim else disabledColor, canTweak, onCycleMalletStrike)
                    if (malletPatch.instrument == MalletInstrument.VIBRAPHONE) {
                        val suspended = malletPatch.articulation == MalletArticulation.DEAD_STROKE
                        val speed = when {
                            suspended -> "HOLD"
                            malletPatch.motorHz == 0f -> "OFF"
                            else -> "%.1f Hz".format(Locale.ROOT, malletPatch.motorHz)
                        }
                        val depth = if (malletPatch.motorHz > 0f) "${(malletPatch.motorDepth * 100f).roundToInt()}%" else "OFF"
                        PadTimbreControl("[MOTOR $speed]",
                            if (!canTweak || suspended) disabledColor else fg, if (!canTweak || suspended) disabledColor else dim,
                            canTweak && !suspended, { onCycleMalletMotor(false) })
                        PadTimbreControl("[DEPTH $depth]",
                            if (!canTweak || malletPatch.motorHz <= 0f) disabledColor else fg, if (!canTweak || malletPatch.motorHz <= 0f) disabledColor else dim,
                            canTweak && malletPatch.motorHz > 0f, { onCycleMalletMotor(true) })
                        val detune = malletPatch.resonatorDetune
                        val cents = (1200 * kotlin.math.log2(detune)).roundToInt()
                        PadTimbreControl("[TUBE ${"%+d".format(Locale.ROOT, cents)}c]",
                            if (canTweak) fg else disabledColor, if (canTweak) dim else disabledColor, canTweak, onCycleMalletTubeTuning)
                        val pedal = if (malletPedalOpen) "OPEN" else "DAMP"
                        PadTimbreControl("[PEDAL $pedal]", accent, accent, true, onToggleMalletPedal)
                    }
                    val buzzActive = malletPatch.buzzAmount > 0.005f
                    val artActive = malletPatch.articulation != MalletArticulation.SINGLE
                    if (malletPatch.buzzControlAvailable) {
                        PadTimbreControl("[BUZZ: ${(malletPatch.buzzAmount * 100f).roundToInt()}%]",
                            if (!canTweak) disabledColor else if (buzzActive) accent else fg,
                            if (!canTweak) disabledColor else if (buzzActive) accent else dim,
                            canTweak, onCycleMalletBuzz)
                    }
                    PadTimbreControl("[ART: ${malletPatch.articulation.shortLabel}]",
                        if (!canTweak) disabledColor else if (artActive) accent else fg,
                        if (!canTweak) disabledColor else if (artActive) accent else dim,
                        canTweak, onCycleMalletArticulation)
                    PadTimbreControl("[STAGE ${malletPatch.stageLabel()}]",
                        if (canTweak) fg else disabledColor,
                        if (canTweak) dim else disabledColor,
                        canTweak, onCycleMalletStage)
                    if (malletPatch.articulation == MalletArticulation.GLISS) {
                        PadTimbreControl("[GLISS: ${malletPatch.glissPresetLabel()}]",
                            if (canTweak) accent else disabledColor,
                            if (canTweak) accent else disabledColor,
                            canTweak, onCycleMalletGliss)
                    }
                }
            }
        }
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            val trSurface = LocalTrManagerSurface.current
            val activeToggleStyle = resolveTrButtonStyle(trSurface, accent, bg, enabled = true, active = true)
            val chokeColor = if (canTweak && isChoke) accent else dim
            PadTimbreControl(
                label = if (isChoke) "[MG${kitPad?.muteGroup}]" else "[FREE]",
                color = if (!canTweak) disabledColor else if (isChoke) activeToggleStyle.content else fg,
                border = if (canTweak) chokeColor else disabledColor,
                enabled = canTweak,
                onClick = onToggleMuteGroup,
                fill = if (canTweak && isChoke) activeToggleStyle.fill else Color.Transparent
            )
            PadTimbreControl("[${state.mutationCaption()}]", accent, dim, canTweak, onCycleMutationTarget)
            PadTimbreControl("[MUTATE]", if (canTweak) fg else disabledColor,
                if (canTweak) dim else disabledColor, canTweak, onMutatePad)
            if (!state.isPadsTab) {
                val red = if (bg.luminance() > 0.5f) Color(0xFFD32F2F) else Color(0xFFFF5252)
                val rerollColor = if (canTweak) red else disabledColor
                PadTimbreControl("[REROLL]", rerollColor, rerollColor, canTweak, onRerollPad)
            }
            PadTimbreControl("[MIDI · A/B]", if (canTweak) fg else disabledColor, if (canTweak) accent else disabledColor, canTweak, onPerformance)
            if (state.canUndoSelectedPad && canTweak) {
                val original = state.isAbComparingOriginal
                PadTimbreControl(if (original) "[PAD A*]" else "[PAD A/B]", if (original) activeToggleStyle.content else accent,
                    accent, true, onToggleAbPad, fill = if (original) activeToggleStyle.fill else Color.Transparent)
                PadTimbreControl("[UND]", fg, dim, true, onUndoPad)
            }
            if (state.canRedoSelectedPad && canTweak) {
                PadTimbreControl("[RDO]", fg, accent, true, onRedoPad)
            }
            PadTimbreControl(state.mutationPercent?.let { "[$it%]" } ?: "[${state.mutateIntensity.label}]", if (canTweak) accent else disabledColor, if (canTweak) dim else disabledColor, canTweak, onCycleMutateIntensity)
            PadTimbreControl(
                label = if (state.hasBankSnapshotA) "[+A*]" else "[+A]",
                color = if (state.hasBankSnapshotA && !state.isBankSnapshotShowingB) activeToggleStyle.content else fg,
                border = if (state.hasBankSnapshotA) accent else dim,
                enabled = !state.isExporting,
                onClick = { onSaveBankSnapshot(false) },
                fill = if (state.hasBankSnapshotA && !state.isBankSnapshotShowingB) activeToggleStyle.fill else Color.Transparent
            )
            PadTimbreControl(
                label = if (state.hasBankSnapshotB) "[+B*]" else "[+B]",
                color = if (state.hasBankSnapshotB && state.isBankSnapshotShowingB) activeToggleStyle.content else fg,
                border = if (state.hasBankSnapshotB) accent else dim,
                enabled = !state.isExporting,
                onClick = { onSaveBankSnapshot(true) },
                fill = if (state.hasBankSnapshotB && state.isBankSnapshotShowingB) activeToggleStyle.fill else Color.Transparent
            )
            if (state.hasBankSnapshotA || state.hasBankSnapshotB) {
                val bankLabel = if (state.isBankSnapshotShowingB) "[BNK B/A]" else "[BNK A/B]"
                PadTimbreControl(bankLabel, accent, accent, !state.isExporting, onToggleBankAB)
            }
            val canChromatic = hasPad && !state.isExporting
            PadTimbreControl("[16-KEY -> PADS]", if (canChromatic) accent else disabledColor,
                if (canChromatic) accent else disabledColor, canChromatic, onChromaticToCollector)
            PadTimbreControl("[16-KEY -> ZIP]", if (canChromatic) fg else disabledColor,
                if (canChromatic) dim else disabledColor, canChromatic, onChromaticToZip)
        }
    }
}

