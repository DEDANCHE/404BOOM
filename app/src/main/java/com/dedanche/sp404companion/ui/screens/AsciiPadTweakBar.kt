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
import kotlin.math.roundToInt

@Composable
internal fun AsciiPadTweakBar(
    state: GeneratorUiState,
    previewControls: @Composable () -> Unit,
    isLandscape: Boolean,
    panelWidth: Dp,
    fg: Color,
    bg: Color,
    dim: Color,
    accent: Color,
    onVintageSampleTweak: (pitchDelta: Float, levelDelta: Float, hatDecayDelta: Float, attackDeltaMs: Float, bendDeltaSemis: Float, toggleReverse: Boolean) -> Unit,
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
    val samplePatch = activePad?.vintageDrumPatch?.takeIf { it.usesSampleBank }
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
    val panelSize = if (isLandscape) Modifier.heightIn(max = 144.dp).verticalScroll(rememberScrollState()) else Modifier
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, accent)
            .background(bg)
            .then(panelSize)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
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
        if (samplePatch != null) {
            if (samplePatch.isRx5Voice) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TweakStepGroup(
                        TweakParameter("TUNE", "%+.0fst".format(Locale.ROOT, samplePatch.pitchSemitones),
                            { onVintageSampleTweak(-1f, 0f, 0f, 0f, 0f, false) },
                            { onVintageSampleTweak(1f, 0f, 0f, 0f, 0f, false) }),
                        fg, dim, accent, Modifier.weight(1f).height(32.dp), canTweak
                    )
                    TweakStepGroup(
                        TweakParameter("ATK", "${samplePatch.attackMs.roundToInt()}ms",
                            { onVintageSampleTweak(0f, 0f, 0f, -10f, 0f, false) },
                            { onVintageSampleTweak(0f, 0f, 0f, 10f, 0f, false) }),
                        fg, dim, accent, Modifier.weight(1f).height(32.dp), canTweak
                    )
                    TweakStepGroup(
                        TweakParameter("DEC", "${(samplePatch.decayScale * 100f).roundToInt()}%",
                            { onVintageSampleTweak(0f, 0f, -0.1f, 0f, 0f, false) },
                            { onVintageSampleTweak(0f, 0f, 0.1f, 0f, 0f, false) }),
                        fg, dim, accent, Modifier.weight(1f).height(32.dp), canTweak
                    )
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    TweakStepGroup(
                        TweakParameter("BEND", "%+.0fst".format(Locale.ROOT, samplePatch.pitchEnvSemitones),
                            { onVintageSampleTweak(0f, 0f, 0f, 0f, -2f, false) },
                            { onVintageSampleTweak(0f, 0f, 0f, 0f, 2f, false) }),
                        fg, dim, accent, Modifier.weight(1f).height(32.dp), canTweak
                    )
                    TweakStepGroup(
                        TweakParameter("VOL", "${(samplePatch.level * 100f).roundToInt()}%",
                            { onVintageSampleTweak(0f, -0.05f, 0f, 0f, 0f, false) },
                            { onVintageSampleTweak(0f, 0.05f, 0f, 0f, 0f, false) }),
                        fg, dim, accent, Modifier.weight(1f).height(32.dp), canTweak
                    )
                    val revOn = samplePatch.reverse
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(32.dp)
                            .background(if (revOn && canTweak) accent else Color.Transparent)
                            .border(1.dp, if (!canTweak) disabledColor else if (revOn) accent else dim)
                            .clickable(enabled = canTweak) {
                                onVintageSampleTweak(0f, 0f, 0f, 0f, 0f, true)
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (revOn) "[REV ON]" else "[REV OFF]",
                            color = if (!canTweak) disabledColor else if (revOn) bg else fg,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    }
                }
            } else {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (samplePatch.hasSampleTuning) {
                        TweakStepGroup(
                            TweakParameter("TUNE", "%+.0fst".format(Locale.ROOT, samplePatch.pitchSemitones),
                                { onVintageSampleTweak(-1f, 0f, 0f, 0f, 0f, false) },
                                { onVintageSampleTweak(1f, 0f, 0f, 0f, 0f, false) }),
                            fg, dim, accent, Modifier.weight(1f).height(32.dp), canTweak
                        )
                    }
                    if (samplePatch.hasSampleHatDecay) {
                        TweakStepGroup(
                            TweakParameter("DEC", "${(samplePatch.decayScale * 50f).roundToInt()}%",
                                { onVintageSampleTweak(0f, 0f, -0.1f, 0f, 0f, false) },
                                { onVintageSampleTweak(0f, 0f, 0.1f, 0f, 0f, false) }),
                            fg, dim, accent, Modifier.weight(1f).height(32.dp), canTweak
                        )
                    } else if (samplePatch.isSp12Voice) {
                        TweakStepGroup(
                            TweakParameter("DEC", "${(samplePatch.decayScale * 100f).roundToInt()}%",
                                { onVintageSampleTweak(0f, 0f, -0.1f, 0f, 0f, false) },
                                { onVintageSampleTweak(0f, 0f, 0.1f, 0f, 0f, false) }),
                            fg, dim, accent, Modifier.weight(1f).height(32.dp), canTweak
                        )
                    }
                    TweakStepGroup(
                        TweakParameter("VOL", "${(samplePatch.level * 100f).roundToInt()}%",
                            { onVintageSampleTweak(0f, -0.05f, 0f, 0f, 0f, false) },
                            { onVintageSampleTweak(0f, 0.05f, 0f, 0f, 0f, false) }),
                        fg, dim, accent, Modifier.weight(1f).height(32.dp), canTweak
                    )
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
        if (!hasPad && state.isVintageDrumTab && state.resolvedVintageDrumGenre.usesSampleBanks) return@Column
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
            val sfx2Patch = activePad?.sfx2Patch
            if (sfx2Patch != null) {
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
                        .padding(horizontal = 7.dp, vertical = 6.dp)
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
                        .padding(horizontal = 7.dp, vertical = 6.dp)
                )
            }
            val vintagePatch = activePad?.vintageDrumPatch
            if (vintagePatch != null) {
                val vInfo = VintageDrumSynth.presetInfo(vintagePatch.presetId)
                val styleTag = VintageDrumSynth.STYLE_LABELS.getOrElse(vintagePatch.modernStyle) { "ORIG" }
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
                        .padding(horizontal = 7.dp, vertical = 6.dp)
                )
                if (!state.isVintageDrumTab) {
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
                            .padding(horizontal = 7.dp, vertical = 6.dp)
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
                            .padding(horizontal = 7.dp, vertical = 6.dp)
                    )
                }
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
        val columns = when {
            isLandscape && panelWidth >= 676.dp -> 6
            panelWidth >= 394.dp -> 3
            else -> 2
        }
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            for (row in parameters.chunked(columns)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    for (parameter in row) {
                        val cell = Modifier.weight(1f).height(32.dp)
                        if (parameter == null) Spacer(cell)
                        else TweakStepGroup(parameter, fg, dim, accent, cell, canTweak)
                    }
                }
            }
        }
    }
}

private data class TweakParameter(val label: String, val value: String, val minus: () -> Unit, val plus: () -> Unit)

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
        modifier = modifier.then(gestures).heightIn(min = 26.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(label, color = color, fontFamily = FontFamily.Monospace,
            fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1)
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
        fontSize = 9.sp,
        fontWeight = FontWeight.Bold,
        maxLines = 1,
        modifier = Modifier
            .border(1.dp, border)
            .background(fill)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 7.dp, vertical = 6.dp)
    )
}
