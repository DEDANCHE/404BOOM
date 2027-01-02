package com.dedanche.sp404companion.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import kotlinx.coroutines.flow.StateFlow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dedanche.sp404companion.core.audio.ChopMode
import com.dedanche.sp404companion.core.storage.KitShareCodec
import com.dedanche.sp404companion.core.audio.DrumHitBank
import com.dedanche.sp404companion.core.audio.KitDynamicsMode
import com.dedanche.sp404companion.core.audio.MalletBarSynth
import com.dedanche.sp404companion.core.audio.MasterColorMode
import com.dedanche.sp404companion.core.audio.MusicalScale
import com.dedanche.sp404companion.core.audio.PadBlendConfig
import com.dedanche.sp404companion.core.audio.Sub808Synth
import com.dedanche.sp404companion.core.audio.TailLimitMode
import com.dedanche.sp404companion.core.audio.VintageDrumGenre
import com.dedanche.sp404companion.core.audio.VintageDrumSynth
import com.dedanche.sp404companion.core.audio.VintageMachineGroup
import com.dedanche.sp404companion.core.storage.PresetVaultFilter
import com.dedanche.sp404companion.core.trxs.MachineType
import com.dedanche.sp404companion.core.usb.BusFxRoutingMode
import com.dedanche.sp404companion.core.usb.Sp404FxBus
import com.dedanche.sp404companion.core.usb.UsbExportTarget
import com.dedanche.sp404companion.core.usb.WavBitFormat
import com.dedanche.sp404companion.core.usb.UsbMidiLiveTarget
import com.dedanche.sp404companion.ui.screens.trxs.TrXsManagerScreen
import com.dedanche.sp404companion.ui.viewmodel.AsciiTheme
import com.dedanche.sp404companion.ui.viewmodel.EngineTab
import com.dedanche.sp404companion.ui.viewmodel.GeneratorUiState
import com.dedanche.sp404companion.ui.viewmodel.MixtapeTemplate
import com.dedanche.sp404companion.ui.viewmodel.RandomPadGeneratorViewModel
import com.dedanche.sp404companion.ui.viewmodel.ScreenOrientationMode
import com.dedanche.sp404companion.ui.viewmodel.TweakDisplayValues
import com.dedanche.sp404companion.ui.viewmodel.isEmptyCollectorSlot
import com.dedanche.sp404companion.ui.viewmodel.shortAsciiLabel
import com.dedanche.sp404companion.ui.viewmodel.tweakDisplayValues
import com.dedanche.sp404companion.ui.viewmodel.telemetrySummary
import com.dedanche.sp404companion.ui.viewmodel.*
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale

@Composable
fun AsciiGeneratorTweakPanel(
    state: GeneratorUiState,
    viewModel: RandomPadGeneratorViewModel,
    haptics: HapticFeedback,
    previewControls: @Composable () -> Unit,
    isLandscape: Boolean,
    panelWidth: Dp,
    fg: Color,
    bg: Color,
    dim: Color,
    accent: Color
) {
                    val openMutation = mutationPicker(state, viewModel, fg, bg, dim, accent)
                    var showPerformance by remember(state.activeTab) { mutableStateOf(false) }
                    if (showPerformance) PerformanceDialog(viewModel, state, fg, bg, accent, dim) { showPerformance = false }
                    val audioPerformance by viewModel.previewPerformance.collectAsState()
                    audioPerformance.error?.let { message ->
                        Text(message, color = accent, fontFamily = FontFamily.Monospace, fontSize = 10.sp)
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    AsciiPadTweakBar(
                        state = state,
                        original = viewModel.comparePair(state)?.first,
                        previewControls = previewControls,
                        isLandscape = isLandscape,
                        panelWidth = panelWidth,
                        fg = fg,
                        bg = bg,
                        dim = dim,
                        accent = accent,
                        onTweak = { pitch, decay, tone, drive, punch, res ->
                            if (state.hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            viewModel.tweakSelectedPad(
                                pitchDeltaSemis = pitch,
                                decayMult = decay,
                                toneMult = tone,
                                driveDelta = drive,
                                punchDelta = punch,
                                resDelta = res
                            )
                        },
                        onRerollPad = {
                            if (state.hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            viewModel.rerollSelectedPad()
                        },
                        onMutatePad = {
                            if (state.hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            viewModel.mutateSelectedPad()
                        },
                        onEngineParameter = { parameter, delta ->
                            if (state.hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            viewModel.tweakSelectedPadEngineParameter(parameter, delta)
                        },
                        onSetKnob = { specId, normalizedValue ->
                            if (state.hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            viewModel.setSelectedPadKnob(specId, normalizedValue)
                        },
                        onToggleMuteGroup = {
                            if (state.hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            viewModel.toggleSelectedPadMuteGroup()
                        },
                        onToggleAbPad = {
                            if (state.hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            viewModel.toggleSelectedPadAB()
                        },
                        onPerformance = { showPerformance = true },
                        onUndoPad = {
                            if (state.hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            viewModel.undoSelectedPadEdit()
                        },
                        onRedoPad = {
                            if (state.hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            viewModel.redoSelectedPadEdit()
                        },
                        onCycleMutationTarget = { openMutation() },
                        onCycleMutateIntensity = {
                            if (state.hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            viewModel.cycleMutateIntensity()
                        },
                        onSaveBankSnapshot = { isSlotB ->
                            if (state.hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            viewModel.saveBankSnapshot(isSlotB)
                        },
                        onToggleBankAB = {
                            if (state.hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            viewModel.toggleBankAB()
                        },
                        onCycleAddMode = {
                            if (state.hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            viewModel.cycleSelectedPadAdditiveMode()
                        },
                        onCycleAddFormant = {
                            if (state.hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            viewModel.cycleSelectedPadAddFormant()
                        },
                        onCycleAddOddEven = {
                            if (state.hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            viewModel.cycleSelectedPadAddOddEven()
                        },
                        onCycleChipWaveform = {
                            if (state.hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            viewModel.cycleSelectedPadChipWaveform()
                        },
                        onCycleChipBitDepth = {
                            if (state.hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            viewModel.cycleSelectedPadChipBitDepth()
                        },
                        onCycleChipClockMode = {
                            if (state.hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            viewModel.cycleSelectedPadChipClockMode()
                        },
                        onCycleFm = { p, op ->
                            if (state.hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            viewModel.cycleSelectedPadFm(p, op)
                        },
                        onCycleHybrid = { target ->
                            if (state.hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            viewModel.cycleSelectedPadHybrid(target)
                        },
                        onCycleMalletInstrument = {
                            if (state.hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            viewModel.cycleSelectedPadMalletInstrument()
                        },
                        onCycleMalletMaterial = {
                            if (state.hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            viewModel.cycleSelectedPadMalletMaterial()
                        },
                        onDampMallet = {
                            state.activePads.getOrNull(state.selectedPadIndex)?.kitPad?.let { pad ->
                                viewModel.previewPlayer.dampPad(pad, 115)
                            }
                        },
                        onCycleMalletBuzz = {
                            if (state.hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            viewModel.cycleSelectedPadMalletBuzz()
                        },
                        onCycleMalletStrike = {
                            if (state.hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            viewModel.cycleSelectedPadMalletStrike()
                        },
                        onCycleMalletMotor = { depth ->
                            if (state.hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            viewModel.cycleSelectedPadMalletMotor(depth)
                        },
                        onCycleMalletTubeTuning = {
                            if (state.hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            viewModel.cycleSelectedPadMalletTubeTuning()
                        },
                        malletPedalOpen = audioPerformance.malletPedalOpen,
                        onToggleMalletPedal = {
                            if (state.hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            viewModel.toggleMalletPedal()
                        },
                        onCycleMalletArticulation = {
                            if (state.hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            viewModel.cycleSelectedPadMalletArticulation()
                        },
                        onCycleMalletStage = {
                            if (state.hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            viewModel.cycleSelectedPadMalletStage()
                        },
                        onCycleMalletGliss = {
                            if (state.hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            viewModel.cycleSelectedPadMalletGliss()
                        },
                        onChromaticToCollector = {
                            if (state.hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            viewModel.generateChromaticBankToCollector()
                        },
                        onChromaticToZip = {
                            if (state.hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            viewModel.exportChromaticBankZip()
                        }
                    )

}
