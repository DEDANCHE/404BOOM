package com.dedanche.sp404companion.ui.screens.trxs

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dedanche.sp404companion.core.trxs.KitData
import com.dedanche.sp404companion.core.trxs.MachineType
import com.dedanche.sp404companion.core.trxs.PadSlot
import com.dedanche.sp404companion.core.trxs.TrDspProcessor
import com.dedanche.sp404companion.core.trxs.TrXsAudioBackend
import com.dedanche.sp404companion.ui.screens.LocalTrManagerSurface
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.roundToInt

data class TrPadUndoSnapshot(
    val audio: ShortArray?,
    val sampleRate: Int,
    val channels: Int,
    val name: String,
    val category: Int,
    val romToneId: Int?,
    val color: Int,
    val level: Int,
    val pan: Int,
    val tune: Int,
    val decay: Int
)

data class TrKitUndoEntry(
    val snapshots: Map<Int, TrPadUndoSnapshot>,
    val label: String
)

fun captureSlotSnapshot(slot: PadSlot): TrPadUndoSnapshot = TrPadUndoSnapshot(
    audio = slot.audio?.clone(),
    sampleRate = slot.sampleRate,
    channels = slot.channels,
    name = slot.name,
    category = slot.category,
    romToneId = slot.romToneId,
    color = slot.color,
    level = slot.level,
    pan = slot.pan,
    tune = slot.tune,
    decay = slot.decay
)


@Composable
fun TrXsPadEditorSection(
    kit: KitData,
    activeSlot: PadSlot,
    startTrim: Float,
    endTrim: Float,
    onTrimChange: (Float, Float) -> Unit,
    pitchSemitones: Float,
    onPitchSemitonesChange: (Float) -> Unit,
    canUndo: Boolean,
    canRedo: Boolean,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onPushUndo: (TrKitUndoEntry) -> Unit,
    fg: Color,
    bg: Color,
    dim: Color,
    accent: Color,
    palette: TrXsPalette,
    hapticsEnabled: Boolean,
    audioPlayer: TrXsAudioBackend,
    isRenderingPreview: Boolean,
    onCancelPreview: () -> Unit,
    onLaunchPreview: (suspend (kotlinx.coroutines.CoroutineScope) -> Unit) -> Unit,
    onPickAudioSample: () -> Unit,
    onPickSampleFolder: () -> Unit,
    onUpdatePadParams: (Int, Int?, Int?, Int?, Int?) -> Unit,
    onKitUpdated: (KitData, String?, Boolean) -> Unit,
    onRunDspAsync: (String, (KitData, () -> Unit) -> Pair<KitData, String>?, () -> Unit) -> Unit,
    onOpenSwapDialog: () -> Unit,
    modifier: Modifier = Modifier
) {
    val pitchInt = pitchSemitones.roundToInt()
    val rawSize = activeSlot.audio?.size ?: 0
    val hasTrim = startTrim > 0f || endTrim < 1f
    val ch = activeSlot.channels.coerceAtLeast(1)
    val totalFrames = rawSize / ch
    val trimmedEstSize = if (hasTrim && totalFrames > 0) {
        val sFrame = (totalFrames * startTrim.coerceIn(0f, 0.99f)).toInt()
        val eFrame = (totalFrames * endTrim.coerceIn(0.01f, 1f)).toInt()
        (eFrame - sFrame).coerceAtLeast(1) * ch
    } else rawSize
    val pitchFits = pitchInt == 0 || TrDspProcessor.pitchFits(rawSize, activeSlot.channels, pitchInt.toFloat())
    val previewPitchFits = pitchInt == 0 || TrDspProcessor.pitchFits(trimmedEstSize, activeSlot.channels, pitchInt.toFloat())
    val tr = LocalTrManagerSurface.current
    val hdrShape = if (tr != null) RoundedCornerShape(6.dp) else RectangleShape
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(if (tr != null) 8.dp else 6.dp)
    ) {
        val hdrMod = if (tr != null) {
            Modifier
                .fillMaxWidth()
                .clip(hdrShape)
                .background(tr.screen, hdrShape)
                .border(1.dp, tr.border, hdrShape)
                .padding(horizontal = 10.dp, vertical = 6.dp)
        } else Modifier.fillMaxWidth()
        Row(
            modifier = hdrMod,
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "PAD ${activeSlot.padId} EDITOR",
                color = tr?.muted ?: dim,
                fontFamily = if (tr != null) FontFamily.SansSerif else FontFamily.Monospace,
                fontSize = if (tr != null) 12.sp else 10.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = activeSlot.name.ifEmpty { if (activeSlot.isUserSample) "USER SAMPLE" else "909 ROM" },
                color = if (activeSlot.isUserSample) (tr?.signal ?: accent) else (tr?.text ?: fg),
                fontFamily = FontFamily.Monospace,
                fontSize = if (tr != null) 12.sp else 10.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        var fadeInMs by remember(kit.machine, activeSlot.padId, activeSlot.audio) { mutableFloatStateOf(0f) }
        var fadeOutMs by remember(kit.machine, activeSlot.padId, activeSlot.audio) { mutableFloatStateOf(0f) }

        TrXsWaveformView(
            slot = activeSlot,
            startTrim = startTrim,
            endTrim = endTrim,
            onTrimChange = onTrimChange,
            fg = fg,
            bg = bg,
            dim = dim,
            accent = accent,
            palette = palette,
            hapticsEnabled = hapticsEnabled,
            fadeInMs = fadeInMs,
            fadeOutMs = fadeOutMs
        )

        // Primary sample buttons
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            TrAsciiPillButton(
                label = if (isRenderingPreview) "[...]" else "[PLAY]",
                fg = fg,
                bg = bg,
                enabled = previewPitchFits && !isRenderingPreview,
                modifier = Modifier.weight(1f)
            ) {
                if (!activeSlot.isUserSample || activeSlot.audio == null) {
                    onCancelPreview()
                    audioPlayer.playRomPreview(
                        padId = activeSlot.padId,
                        tune = activeSlot.tune,
                        decay = activeSlot.decay,
                        level = activeSlot.level
                    )
                    return@TrAsciiPillButton
                }
                val raw = activeSlot.audio ?: return@TrAsciiPillButton
                val sr = activeSlot.sampleRate
                val ch = activeSlot.channels
                val gain = (activeSlot.level.coerceIn(0, 127) / 127f)
                val sTrim = startTrim
                val eTrim = endTrim
                val pitch = pitchInt.toFloat()
                val fi = fadeInMs
                val fo = fadeOutMs
                val needsDsp = hasTrim || abs(pitch) >= 1f || fi > 0.5f || fo > 0.5f
                if (!needsDsp) {
                    onCancelPreview()
                    audioPlayer.play(raw, sr, ch, gain = gain)
                } else {
                    onLaunchPreview { playScope ->
                        var preview = raw
                        playScope.ensureActive()
                        if (hasTrim) {
                            preview = TrDspProcessor.trim(preview, ch, sTrim, eTrim)
                        }
                        playScope.ensureActive()
                        if (abs(pitch) >= 1f) {
                            preview = TrDspProcessor.pitchShift(preview, ch, pitch) { playScope.ensureActive() }
                        }
                        playScope.ensureActive()
                        if (fi > 0.5f || fo > 0.5f) {
                            preview = TrDspProcessor.applyFade(preview, sr, ch, fi, fo)
                        }
                        playScope.ensureActive()
                        audioPlayer.play(preview, sr, ch, gain = gain)
                    }
                }
            }
            TrAsciiPillButton(
                label = "[STOP]",
                fg = dim,
                bg = bg,
                modifier = Modifier.weight(0.85f),
                onClick = onCancelPreview
            )
            TrAsciiPillButton(
                label = "[LOAD]",
                fg = accent,
                bg = bg,
                filled = true,
                modifier = Modifier.weight(1f),
                onClick = onPickAudioSample
            )
            TrAsciiPillButton(
                label = "[DIR]",
                fg = fg,
                bg = bg,
                modifier = Modifier.weight(1f),
                onClick = onPickSampleFolder
            )
            if (activeSlot.isUserSample && activeSlot.audio != null) {
                val padIdx = activeSlot.index
                val padId = activeSlot.padId
                TrAsciiPillButton(
                    label = "[TRIM]",
                    enabled = hasTrim,
                    fg = palette.positive,
                    bg = bg,
                    modifier = Modifier.weight(1f)
                ) {
                    val sTrim = startTrim
                    val eTrim = endTrim
                    val undoEntry = TrKitUndoEntry(mapOf(padIdx to captureSlotSnapshot(activeSlot)), "TRIM $padId")
                    onRunDspAsync(
                        "TRIMMING $padId...",
                        { copy, checkCancelled ->
                            checkCancelled()
                            val s = copy.slots.getOrNull(padIdx) ?: return@onRunDspAsync null
                            val aud = s.audio ?: return@onRunDspAsync null
                            s.audio = TrDspProcessor.trim(aud, s.channels, sTrim, eTrim)
                            copy to "TRIMMED $padId"
                        },
                        {
                            onPushUndo(undoEntry)
                            onTrimChange(0f, 1f)
                        }
                    )
                }
            }
        }

        // Sound Design DSP suite
        if (activeSlot.isUserSample && activeSlot.audio != null) {
            val padIdx = activeSlot.index
            val padId = activeSlot.padId
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, dim)
                    .padding(6.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = if (!pitchFits) ">4MB: TRIM" else "PITCH ${if (pitchInt > 0) "+$pitchInt" else "$pitchInt"}st",
                        color = if (!pitchFits) palette.danger else fg,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.widthIn(min = 78.dp)
                    )
                    Slider(
                        value = pitchSemitones,
                        onValueChange = onPitchSemitonesChange,
                        valueRange = -12f..12f,
                        steps = 23,
                        modifier = Modifier.weight(1f),
                        colors = SliderDefaults.colors(thumbColor = fg, activeTrackColor = fg, inactiveTrackColor = dim)
                    )
                    TrAsciiPillButton(
                        label = "[APPLY]",
                        fg = accent,
                        bg = bg,
                        enabled = pitchFits && abs(pitchInt) >= 1
                    ) {
                        val semi = pitchInt.toFloat()
                        val undoEntry = TrKitUndoEntry(mapOf(padIdx to captureSlotSnapshot(activeSlot)), "PITCH $padId")
                        onRunDspAsync(
                            "PITCH SHIFTING $padId...",
                            { copy, checkCancelled ->
                                checkCancelled()
                                val s = copy.slots.getOrNull(padIdx) ?: return@onRunDspAsync null
                                val aud = s.audio ?: return@onRunDspAsync null
                                s.audio = TrDspProcessor.pitchShift(aud, s.channels, semi, checkCancelled)
                                copy to "PITCH ${if (pitchInt > 0) "+$pitchInt" else "$pitchInt"}st -> $padId"
                            },
                            {
                                onPushUndo(undoEntry)
                                onPitchSemitonesChange(0f)
                            }
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    TrAsciiPillButton("[REV]", fg, bg, modifier = Modifier.weight(1f)) {
                        val undoEntry = TrKitUndoEntry(mapOf(padIdx to captureSlotSnapshot(activeSlot)), "REV $padId")
                        onRunDspAsync(
                            "REVERSING $padId...",
                            { copy, checkCancelled ->
                                checkCancelled()
                                val s = copy.slots.getOrNull(padIdx) ?: return@onRunDspAsync null
                                val aud = s.audio ?: return@onRunDspAsync null
                                s.audio = TrDspProcessor.reverseAudio(aud, s.channels)
                                copy to "REVERSED $padId"
                            },
                            { onPushUndo(undoEntry) }
                        )
                    }
                    TrAsciiPillButton("[DECLICK]", fg, bg, modifier = Modifier.weight(1f)) {
                        val undoEntry = TrKitUndoEntry(mapOf(padIdx to captureSlotSnapshot(activeSlot)), "DECLICK $padId")
                        onRunDspAsync(
                            "DECLICK $padId...",
                            { copy, checkCancelled ->
                                checkCancelled()
                                val s = copy.slots.getOrNull(padIdx) ?: return@onRunDspAsync null
                                val aud = s.audio ?: return@onRunDspAsync null
                                s.audio = TrDspProcessor.applyFade(aud, s.sampleRate, s.channels, 3f, 3f)
                                copy to "DECLICK 3MS $padId"
                            },
                            { onPushUndo(undoEntry) }
                        )
                    }
                    TrAsciiPillButton(
                        label = if (activeSlot.channels == 1) "[MONO]" else "[->MONO]",
                        fg = accent,
                        bg = bg,
                        enabled = activeSlot.channels > 1,
                        modifier = Modifier.weight(1f)
                    ) {
                        val undoEntry = TrKitUndoEntry(mapOf(padIdx to captureSlotSnapshot(activeSlot)), "MONO $padId")
                        onRunDspAsync(
                            "MONO $padId...",
                            { copy, checkCancelled ->
                                checkCancelled()
                                val s = copy.slots.getOrNull(padIdx) ?: return@onRunDspAsync null
                                val aud = s.audio ?: return@onRunDspAsync null
                                s.audio = TrDspProcessor.convertToMono(aud, s.channels)
                                s.channels = 1
                                copy to "MONO $padId"
                            },
                            { onPushUndo(undoEntry) }
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    TrAsciiPillButton(
                        label = "[22K]",
                        fg = fg,
                        bg = bg,
                        enabled = activeSlot.sampleRate > 24000,
                        modifier = Modifier.weight(0.9f)
                    ) {
                        val undoEntry = TrKitUndoEntry(mapOf(padIdx to captureSlotSnapshot(activeSlot)), "22K $padId")
                        onRunDspAsync(
                            "DOWNSAMPLING $padId...",
                            { copy, checkCancelled ->
                                val s = copy.slots.getOrNull(padIdx) ?: return@onRunDspAsync null
                                val aud = s.audio ?: return@onRunDspAsync null
                                val (resamp, newSr) = TrDspProcessor.downsample22k(aud, s.sampleRate, s.channels, checkCancelled)
                                s.audio = resamp
                                s.sampleRate = newSr
                                copy to "22.05K $padId"
                            },
                            { onPushUndo(undoEntry) }
                        )
                    }
                    TrAsciiPillButton("[1BLK]", fg, bg, modifier = Modifier.weight(0.9f)) {
                        val undoEntry = TrKitUndoEntry(mapOf(padIdx to captureSlotSnapshot(activeSlot)), "1BLK $padId")
                        onRunDspAsync(
                            "FITTING 1BLK $padId...",
                            { copy, checkCancelled ->
                                checkCancelled()
                                val s = copy.slots.getOrNull(padIdx) ?: return@onRunDspAsync null
                                val aud = s.audio ?: return@onRunDspAsync null
                                s.audio = TrDspProcessor.fitToOneBlock(aud, s.sampleRate, s.channels)
                                copy to "FIT 1BLK $padId"
                            },
                            { onPushUndo(undoEntry) }
                        )
                    }
                    TrAsciiPillButton("[NORM]", fg, bg, modifier = Modifier.weight(0.95f)) {
                        val undoEntry = TrKitUndoEntry(mapOf(padIdx to captureSlotSnapshot(activeSlot)), "NORM $padId")
                        onRunDspAsync(
                            "NORMALIZING $padId...",
                            { copy, checkCancelled ->
                                checkCancelled()
                                val s = copy.slots.getOrNull(padIdx) ?: return@onRunDspAsync null
                                val aud = s.audio ?: return@onRunDspAsync null
                                s.audio = TrDspProcessor.normalize(aud)
                                copy to "NORM 0dBFS $padId"
                            },
                            { onPushUndo(undoEntry) }
                        )
                    }
                    val slots = kit.slots.take(kit.padCount)
                    TrAsciiPillButton(
                        "[AUTO-FIT]", accent, bg, modifier = Modifier.weight(1.25f),
                        enabled = kit.exceedsKitLimit || slots.any { it.allocatedBytes > KitData.MAX_SAMPLE_BYTES }
                    ) {
                        // Cap each sample, then reduce only the longest allocations until the kit fits.
                        val limits = slots.map { minOf(it.allocatedBlocks, KitData.MAX_SAMPLE_BYTES / KitData.BLOCK_SIZE) }.toMutableList()
                        var excess = limits.sum() - KitData.MAX_KIT_BLOCKS
                        while (excess > 0) {
                            val largest = limits.indices.maxByOrNull { limits[it] } ?: return@TrAsciiPillButton
                            limits[largest]--
                            excess--
                        }
                        val allSnaps = slots.indices.filter { slots[it].allocatedBlocks > limits[it] }
                            .associateWith { captureSlotSnapshot(slots[it]) }
                        val undoEntry = TrKitUndoEntry(allSnaps, "AUTO-FIT KIT")
                        onRunDspAsync(
                            "AUTO-FITTING KIT...",
                            { copy, checkCancelled ->
                                val beforeBlk = copy.totalAllocatedBlocks
                                for (index in allSnaps.keys) {
                                    checkCancelled()
                                    val slot = copy.slots[index]
                                    val audio = slot.audio ?: return@onRunDspAsync null
                                    slot.audio = TrDspProcessor.fitToBlocks(audio, slot.sampleRate, slot.channels, limits[index])
                                }
                                val saved = beforeBlk - copy.totalAllocatedBlocks
                                copy to "AUTO-FIT: ${allSnaps.size} PADS (-$saved BLK)"
                            },
                            { if (allSnaps.isNotEmpty()) onPushUndo(undoEntry) }
                        )
                    }
                }

                // Fade In / Out sliders (full-width row) + dedicated Fade/Undo/Redo row below
                val foColor = palette.secondary
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("FI:${fadeInMs.roundToInt()}ms", color = accent, fontFamily = FontFamily.Monospace, fontSize = 9.sp)
                        Slider(
                            value = fadeInMs,
                            onValueChange = { fadeInMs = it },
                            valueRange = 0f..300f,
                            colors = SliderDefaults.colors(thumbColor = accent, activeTrackColor = accent, inactiveTrackColor = dim)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text("FO:${fadeOutMs.roundToInt()}ms", color = foColor, fontFamily = FontFamily.Monospace, fontSize = 9.sp)
                        Slider(
                            value = fadeOutMs,
                            onValueChange = { fadeOutMs = it },
                            valueRange = 0f..500f,
                            colors = SliderDefaults.colors(thumbColor = foColor, activeTrackColor = foColor, inactiveTrackColor = dim)
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    TrAsciiPillButton(
                        label = "[APPLY FADE]",
                        fg = fg,
                        bg = bg,
                        enabled = fadeInMs > 0.5f || fadeOutMs > 0.5f,
                        modifier = Modifier.weight(1f)
                    ) {
                        val fi = fadeInMs
                        val fo = fadeOutMs
                        val undoEntry = TrKitUndoEntry(mapOf(padIdx to captureSlotSnapshot(activeSlot)), "FADE $padId")
                        onRunDspAsync(
                            "APPLYING FADE $padId...",
                            { copy, checkCancelled ->
                                checkCancelled()
                                val s = copy.slots.getOrNull(padIdx) ?: return@onRunDspAsync null
                                val aud = s.audio ?: return@onRunDspAsync null
                                s.audio = TrDspProcessor.applyFade(aud, s.sampleRate, s.channels, fi, fo)
                                copy to "FADE $padId"
                            },
                            {
                                onPushUndo(undoEntry)
                                fadeInMs = 0f
                                fadeOutMs = 0f
                            }
                        )
                    }
                    TrAsciiPillButton("[< UNDO]", fg, bg, enabled = canUndo, modifier = Modifier.weight(0.75f), onClick = onUndo)
                    TrAsciiPillButton("[REDO >]", fg, bg, enabled = canRedo, modifier = Modifier.weight(0.75f), onClick = onRedo)
                }
            }
        } else if (canUndo || canRedo) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.End)
            ) {
                TrAsciiPillButton("[< UNDO]", fg, bg, enabled = canUndo, onClick = onUndo)
                TrAsciiPillButton("[REDO >]", fg, bg, enabled = canRedo, onClick = onRedo)
            }
        }

        // Hardware Mix & Parameters Card (local drag state -> single commit on release!)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "PAD ${activeSlot.padId} HW MIX & PARAMS",
                color = dim,
                fontFamily = FontFamily.Monospace,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            TrAsciiPillButton(label = "[SWAP/COPY]", fg = accent, bg = bg, onClick = onOpenSwapDialog)
        }

        var localLevel by remember(kit.machine, activeSlot.index, activeSlot.level) { mutableFloatStateOf(activeSlot.level.toFloat()) }
        var localPan by remember(kit.machine, activeSlot.index, activeSlot.pan) { mutableFloatStateOf(activeSlot.pan.toFloat()) }
        var localDecay by remember(kit.machine, activeSlot.index, activeSlot.decay) { mutableFloatStateOf(activeSlot.decay.toFloat()) }
        var localTune by remember(kit.machine, activeSlot.index, activeSlot.tune) { mutableFloatStateOf(activeSlot.tune.toFloat()) }
        val levelColor = palette.slotColor(0)
        val panColor = palette.slotColor(1)
        val decayColor = palette.slotColor(2)
        val tuneColor = accent

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, dim)
                .padding(6.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("LVL", fontSize = 9.sp, fontFamily = FontFamily.Monospace, color = dim)
                        Text("${localLevel.roundToInt()}", fontSize = 9.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, color = levelColor)
                    }
                    Slider(
                        value = localLevel,
                        onValueChange = { localLevel = it },
                        onValueChangeFinished = { onUpdatePadParams(activeSlot.index, localLevel.roundToInt(), null, null, null) },
                        valueRange = 0f..127f,
                        colors = SliderDefaults.colors(thumbColor = levelColor, activeTrackColor = levelColor, inactiveTrackColor = dim)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("PAN", fontSize = 9.sp, fontFamily = FontFamily.Monospace, color = dim)
                        val pInt = localPan.roundToInt()
                        val panLabel = when {
                            pInt < 64 -> "L${64 - pInt}"
                            pInt > 64 -> "R${pInt - 64}"
                            else -> "C"
                        }
                        Text(panLabel, fontSize = 9.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, color = panColor)
                    }
                    Slider(
                        value = localPan,
                        onValueChange = { localPan = it },
                        onValueChangeFinished = { onUpdatePadParams(activeSlot.index, null, localPan.roundToInt(), null, null) },
                        valueRange = 0f..127f,
                        colors = SliderDefaults.colors(thumbColor = panColor, activeTrackColor = panColor, inactiveTrackColor = dim)
                    )
                }
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("DCY", fontSize = 9.sp, fontFamily = FontFamily.Monospace, color = dim)
                        Text("${localDecay.roundToInt()}", fontSize = 9.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, color = decayColor)
                    }
                    Slider(
                        value = localDecay,
                        onValueChange = { localDecay = it },
                        onValueChangeFinished = { onUpdatePadParams(activeSlot.index, null, null, localDecay.roundToInt(), null) },
                        valueRange = 0f..127f,
                        colors = SliderDefaults.colors(thumbColor = decayColor, activeTrackColor = decayColor, inactiveTrackColor = dim)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("TUN", fontSize = 9.sp, fontFamily = FontFamily.Monospace, color = dim)
                        val tInt = localTune.roundToInt()
                        val tuneStr = if (tInt > 0) "+$tInt" else "$tInt"
                        Text(tuneStr, fontSize = 9.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, color = tuneColor)
                    }
                    Slider(
                        value = localTune,
                        onValueChange = { localTune = it },
                        onValueChangeFinished = { onUpdatePadParams(activeSlot.index, null, null, null, localTune.roundToInt()) },
                        valueRange = -100f..100f,
                        colors = SliderDefaults.colors(thumbColor = tuneColor, activeTrackColor = tuneColor, inactiveTrackColor = dim)
                    )
                }
            }
        }

        if (activeSlot.isUserSample && activeSlot.audio != null) {
            TrAsciiPillButton(
                label = "[CLEAR PAD ${activeSlot.padId} -> 909 ROM]",
                fg = palette.danger,
                bg = bg,
                modifier = Modifier.fillMaxWidth()
            ) {
                onCancelPreview()
                onPushUndo(TrKitUndoEntry(mapOf(activeSlot.index to captureSlotSnapshot(activeSlot)), "CLEAR ${activeSlot.padId}"))
                val updated = kit.shallowCopyWithUpdatedSlot(slotIndex = activeSlot.index) { slot ->
                    slot.audio = null
                    slot.channels = 1
                    slot.sampleRate = 44100
                    slot.romToneId = KitData.DEFAULT_ROM_TONE_IDS[slot.padId] ?: 27
                    slot.name = KitData.DEFAULT_ROM_NAMES[slot.padId] ?: "ROM TONE"
                }
                onKitUpdated(updated, "RESET ${activeSlot.padId} -> 909 ROM", false)
            }
        }
    }
}

