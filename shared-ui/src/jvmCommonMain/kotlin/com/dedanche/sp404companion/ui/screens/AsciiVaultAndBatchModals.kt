package com.dedanche.sp404companion.ui.screens

import com.dedanche.sp404companion.core.usb.UsbSamplerDevice
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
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
fun AsciiVaultModal(
    state: GeneratorUiState,
    fg: Color,
    bg: Color,
    dim: Color,
    accent: Color,
    headerBorderBrush: Brush,
    viewModel: RandomPadGeneratorViewModel,
    onLaunchActiveKitPack: () -> Unit,
    onLaunchVaultBackup: () -> Unit,
    onLaunchVaultRestore: () -> Unit,
    onDismiss: () -> Unit
) {
    val haptics = LocalHapticFeedback.current
    val clipboard = LocalClipboardManager.current
    var kitNameInput by remember { mutableStateOf("") }
    var kitTagsInput by remember { mutableStateOf("") }
    var shareCodeInput by remember { mutableStateOf("") }
    var copiedBanner by remember { mutableStateOf(false) }
    var armedDeleteId by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(copiedBanner) {
        if (copiedBanner) {
            delay(1500L)
            copiedBanner = false
        }
    }
    LaunchedEffect(armedDeleteId) {
        if (armedDeleteId != null) {
            delay(3000L)
            armedDeleteId = null
        }
    }
    val filteredKits = remember(state.savedKits, state.vaultSearchQuery, state.vaultFavoritesOnly) {
        PresetVaultFilter.filterKits(state.savedKits, state.vaultSearchQuery, state.vaultFavoritesOnly)
    }
    val currentShareCode by produceState<String?>(
        initialValue = null,
        state.activeTab, state.drumSeedHex, state.sub808SeedHex, state.fmSeedHex,
        state.modalSeedHex, state.chipSeedHex, state.additiveSeedHex,
        state.percSeedHex,
        state.bassDrumSeedHex,
        state.snareDrumSeedHex, state.cowbellAgogoSeedHex, state.hiHatSeedHex, state.handclapSeedHex, state.skankSeedHex, state.sfxSeedHex, state.arcadeSeedHex, state.glitchSeedHex,
        state.resolvedDrumGenre, state.resolved808Genre,
        state.resolvedFmGenre, state.resolvedHybridGenre, state.resolvedChipGenre, state.resolvedAdditiveGenre,
        state.resolvedPercGenre,
        state.resolvedMembraneGenre,
        state.resolvedAfricanPercGenre, state.resolvedAsianPercGenre, state.resolvedMalletGenre, state.resolvedSkankGenre, state.resolvedSfxGenre, state.resolvedArcadeGenre, state.resolvedGlitchGenre, state.resolvedVintageDrumGenre,
        state.membraneSeedHex,
        state.africanPercSeedHex, state.asianPercSeedHex, state.malletSeedHex, state.vintageDrumSeedHex,
        state.activeBpm,
        state.rootNote, state.selectedScale, state.activePads, state.kitTuning,
        state.dynamicsMode, state.tailLimitMode, state.masterColorMode
    ) {
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
            viewModel.buildActiveKitShareCode(state)
        }
    }

    val tr = LocalTrManagerSurface.current
    val tr = LocalTrManagerSurface.current
    val shape = RoundedCornerShape(6.dp)
    Box(
        modifier = Modifier
            .fillMaxSize()
            .clip(shape)
            .background(tr?.window ?: bg.copy(alpha = 0.97f), shape)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
            .border(if (tr != null) BorderStroke(1.dp, tr.border) else BorderStroke(2.dp, headerBorderBrush), shape)
            .padding(if (tr != null) 16.dp else 10.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(if (tr != null) 10.dp else 6.dp)
        ) {
            if (tr != null) {
                DialogHeading("User kit vault", "Save, load & share", onClose = onDismiss)
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "+-- USER KIT VAULT & SHARE --+",
                        color = accent,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = "[X]",
                        color = fg,
                        fontFamily = FontFamily.Monospace,
                        modifier = Modifier
                            .clickable { onDismiss() }
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            // Save current 16-pad kit into persistent local vault
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .border(1.dp, dim)
                        .padding(horizontal = 8.dp, vertical = 7.dp)
                ) {
                    if (kitNameInput.isEmpty()) {
                        Text("KIT NAME...", color = dim, fontFamily = FontFamily.Monospace, fontSize = 11.sp)
                    }
                    BasicTextField(
                        value = kitNameInput,
                        onValueChange = { kitNameInput = it.take(26) },
                        singleLine = true,
                        textStyle = TextStyle(color = fg, fontFamily = FontFamily.Monospace, fontSize = 11.sp),
                        cursorBrush = SolidColor(accent),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                Box(
                    modifier = Modifier
                        .weight(0.75f)
                        .border(1.dp, dim)
                        .padding(horizontal = 8.dp, vertical = 7.dp)
                ) {
                    if (kitTagsInput.isEmpty()) {
                        Text("#TAGS...", color = dim, fontFamily = FontFamily.Monospace, fontSize = 11.sp)
                    }
                    BasicTextField(
                        value = kitTagsInput,
                        onValueChange = { kitTagsInput = it.take(36) },
                        singleLine = true,
                        textStyle = TextStyle(color = accent, fontFamily = FontFamily.Monospace, fontSize = 11.sp),
                        cursorBrush = SolidColor(accent),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                val canSaveVault = state.isEngineTab && !state.isExporting
                Text(
                    text = "[ SAVE ]",
                    color = if (canSaveVault) contrastOnFill(fg, bg) else dim,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .background(if (canSaveVault) fg else bg)
                        .then(if (canSaveVault) Modifier else Modifier.border(1.dp, dim))
                        .clickable(enabled = canSaveVault) {
                            viewModel.saveActiveKitToVault(kitNameInput, kitTagsInput)
                            kitNameInput = ""
                            kitTagsInput = ""
                        }
                        .padding(horizontal = 10.dp, vertical = 7.dp)
                )
            }
            if (!state.isEngineTab) {
                Text(
                    text = "SWITCH TO AN ENGINE TAB TO SAVE OR MORPH KITS",
                    color = dim,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 9.sp
                )
            }
            if (state.statusMessage.isNotBlank()) {
                Text(
                    text = state.statusMessage,
                    color = accent,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 9.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // Compact Patch Share String (Copy / Paste & Import)
            val code = currentShareCode
            val canSharePack = code != null && code.isEmpty() && state.activePads.size == 16 && state.isEngineTab
            val canCopyCode = !code.isNullOrEmpty()
            val canTriggerShare = canCopyCode || (canSharePack && !state.isExporting)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, dim)
                    .padding(horizontal = 6.dp, vertical = 5.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = when {
                        code == null -> "COMPUTING SHARE CODE…"
                        code.length > 72 -> code.take(72) + "…"
                        code.isNotEmpty() -> code
                        canSharePack -> "SHARE THIS KIT WITH A PACK"
                        else -> "NO SHARE CODE"
                    },
                    color = accent,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 9.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = when {
                        copiedBanner -> "[COPIED]"
                        canSharePack -> "[PACK]"
                        else -> "[COPY]"
                    },
                    color = bg,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .padding(start = 6.dp)
                        .background(if (canTriggerShare) accent else dim)
                        .clickable(enabled = canTriggerShare) {
                            if (state.hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            if (canSharePack) {
                                onLaunchActiveKitPack()
                            } else if (!code.isNullOrEmpty()) {
                                clipboard.setText(AnnotatedString(code))
                                copiedBanner = true
                            }
                        }
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .border(1.dp, dim)
                        .padding(horizontal = 8.dp, vertical = 6.dp)
                ) {
                    if (shareCodeInput.isEmpty()) {
                        Text("PASTE KIT SHARE CODE", color = dim, fontFamily = FontFamily.Monospace, fontSize = 10.sp)
                    }
                    BasicTextField(
                        value = shareCodeInput,
                        onValueChange = { shareCodeInput = it },
                        singleLine = true,
                        textStyle = TextStyle(color = fg, fontFamily = FontFamily.Monospace, fontSize = 10.sp),
                        cursorBrush = SolidColor(accent),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                Text(
                    text = "[PASTE]",
                    color = fg,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 10.sp,
                    modifier = Modifier
                        .border(1.dp, fg)
                        .clickable {
                            clipboard.getText()?.text?.let { shareCodeInput = it }
                        }
                        .padding(horizontal = 6.dp, vertical = 6.dp)
                )
                val canLoadCode = !state.isExporting && shareCodeInput.isNotBlank()
                Text(
                    text = "[LOAD]",
                    color = if (canLoadCode) contrastOnFill(accent, bg) else dim,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .background(if (canLoadCode) accent else bg)
                        .then(if (canLoadCode) Modifier else Modifier.border(1.dp, dim))
                        .clickable(enabled = canLoadCode) {
                            if (viewModel.importKitShareCode(shareCodeInput)) {
                                onDismiss()
                            }
                        }
                        .padding(horizontal = 8.dp, vertical = 6.dp)
                )
            }

            // Search & Favorites Filter Bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .border(1.dp, dim)
                        .padding(horizontal = 8.dp, vertical = 5.dp)
                ) {
                    if (state.vaultSearchQuery.isEmpty()) {
                        Text("SEARCH NAME / ENGINE / #TAG...", color = dim, fontFamily = FontFamily.Monospace, fontSize = 10.sp)
                    }
                    BasicTextField(
                        value = state.vaultSearchQuery,
                        onValueChange = { q -> viewModel.setVaultFilter(query = q) },
                        singleLine = true,
                        textStyle = TextStyle(color = fg, fontFamily = FontFamily.Monospace, fontSize = 10.sp),
                        cursorBrush = SolidColor(accent),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                if (state.vaultSearchQuery.isNotEmpty()) {
                    Text(
                        text = "[CLR]",
                        color = dim,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 10.sp,
                        modifier = Modifier
                            .border(1.dp, dim)
                            .clickable { viewModel.setVaultFilter(query = "") }
                            .padding(horizontal = 5.dp, vertical = 5.dp)
                    )
                }
                Text(
                    text = if (state.vaultFavoritesOnly) "[* FAVS]" else "[  FAVS]",
                    color = if (state.vaultFavoritesOnly) bg else accent,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .background(if (state.vaultFavoritesOnly) accent else bg)
                        .border(1.dp, accent)
                        .clickable { viewModel.setVaultFilter(favoritesOnly = !state.vaultFavoritesOnly) }
                        .padding(horizontal = 6.dp, vertical = 5.dp)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "SAVED KITS (${filteredKits.size}/${state.savedKits.size}):",
                    color = dim,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 10.sp
                )
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (state.canPrevActive) {
                        Text(
                            text = "[MORPH PREV]",
                            color = if (!state.isExporting && state.isEngineTab) accent else dim,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier
                                .border(1.dp, if (!state.isExporting && state.isEngineTab) accent else dim)
                                .clickable(enabled = !state.isExporting && state.isEngineTab) {
                                    viewModel.morphWithPrevHistory()
                                    onDismiss()
                                }
                                .padding(horizontal = 5.dp, vertical = 2.dp)
                        )
                    }
                    Text(
                        text = "[BAK ZIP]",
                        color = if (!state.isExporting) fg else dim,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 9.sp,
                        modifier = Modifier
                            .border(1.dp, dim)
                            .clickable(enabled = !state.isExporting) { onLaunchVaultBackup() }
                            .padding(horizontal = 5.dp, vertical = 2.dp)
                    )
                    Text(
                        text = "[RST ZIP]",
                        color = if (!state.isExporting) fg else dim,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 9.sp,
                        modifier = Modifier
                            .border(1.dp, dim)
                            .clickable(enabled = !state.isExporting) { onLaunchVaultRestore() }
                            .padding(horizontal = 5.dp, vertical = 2.dp)
                    )
                }
            }

            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                if (filteredKits.isEmpty()) {
                    item {
                        Text(
                            text = if (state.savedKits.isEmpty()) "(NO SAVED KITS YET — TAP [SAVE] ABOVE)" else "(NO MATCHING KITS)",
                            color = dim,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp,
                            modifier = Modifier.padding(8.dp)
                        )
                    }
                } else {
                    items(filteredKits, key = { it.id }) { kit ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, if (kit.isFavorite) accent else dim)
                                .padding(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable(enabled = !state.isExporting) {
                                        viewModel.loadKitFromVault(kit)
                                        onDismiss()
                                    }
                            ) {
                                Text(
                                    text = "${if (kit.isFavorite) "*" else " "}[${kit.engineTag}] ${kit.name.uppercase()}",
                                    color = fg,
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = if (isDesktopPlatform) 15.sp else 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${kit.genreShort.uppercase()} | ${Sub808Synth.noteName(kit.rootNote)} | ${kit.suggestedBpm} BPM",
                                    color = accent,
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 10.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (kit.tags.isNotEmpty()) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        kit.tags.forEach { tag ->
                                            Text(
                                                text = "#$tag",
                                                color = dim,
                                                fontFamily = FontFamily.Monospace,
                                                fontSize = 9.sp,
                                                modifier = Modifier.clickable {
                                                    viewModel.setVaultFilter(query = tag)
                                                }
                                            )
                                        }
                                    }
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.End)
                            ) {
                                Text(
                                    text = if (kit.isFavorite) "[*]" else "[.]",
                                    color = if (kit.isFavorite) bg else accent,
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier
                                        .background(if (kit.isFavorite) accent else bg)
                                        .border(1.dp, accent)
                                        .clickable {
                                            if (state.hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            viewModel.toggleVaultFavorite(kit.id)
                                        }
                                        .padding(horizontal = 5.dp, vertical = 4.dp)
                                )
                                if (KitShareCodec.isPortableCode(kit.engineTag, kit.shareCode)) {
                                    Text(
                                        text = "[CODE]",
                                        color = accent,
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 10.sp,
                                        modifier = Modifier
                                            .border(1.dp, accent)
                                            .clickable {
                                                if (state.hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                clipboard.setText(AnnotatedString(kit.shareCode))
                                                copiedBanner = true
                                            }
                                            .padding(horizontal = 5.dp, vertical = 4.dp)
                                    )
                                }
                                val canMorph = !state.isExporting && state.isEngineTab
                                Text(
                                    text = "[MRPH]",
                                    color = if (canMorph) accent else dim,
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier
                                        .border(1.dp, if (canMorph) accent else dim)
                                        .clickable(enabled = canMorph) {
                                            viewModel.morphWithVaultKit(kit)
                                            onDismiss()
                                        }
                                        .padding(horizontal = 5.dp, vertical = 4.dp)
                                )
                                Text(
                                    text = "[LOAD]",
                                    color = bg,
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier
                                        .background(if (state.isExporting) dim else fg)
                                        .clickable(enabled = !state.isExporting) {
                                            viewModel.loadKitFromVault(kit)
                                            onDismiss()
                                        }
                                        .padding(horizontal = 6.dp, vertical = 4.dp)
                                )
                                val isArmed = armedDeleteId == kit.id
                                Text(
                                    text = if (isArmed) "[DEL?]" else "[DEL]",
                                    color = if (isArmed) bg else accent,
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 10.sp,
                                    fontWeight = if (isArmed) FontWeight.Bold else FontWeight.Normal,
                                    modifier = Modifier
                                        .background(if (isArmed) accent else bg)
                                        .border(1.dp, if (isArmed) accent else dim)
                                        .clickable {
                                            if (state.hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            if (isArmed) {
                                                armedDeleteId = null
                                                viewModel.deleteKitFromVault(kit.id)
                                            } else {
                                                armedDeleteId = kit.id
                                            }
                                        }
                                        .padding(horizontal = 5.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
    }
}

@Composable
fun AsciiBatchQueueModal(
    state: GeneratorUiState,
    fg: Color,
    bg: Color,
    dim: Color,
    accent: Color,
    prismColors: List<Color>,
    headerBorderBrush: Brush,
    viewModel: RandomPadGeneratorViewModel,
    onRequestBatchUsbPermission: (UsbSamplerDevice) -> Unit,
    onLaunchBatchZipExport: () -> Unit,
    onLaunchBatchUnzippedExport: () -> Unit,
    onDismiss: () -> Unit
) {
    val haptics = LocalHapticFeedback.current
    val allBanks = SP404_BANKS
    val tr = LocalTrManagerSurface.current
    val shape = RoundedCornerShape(6.dp)
    Box(
        modifier = Modifier
            .fillMaxSize()
            .clip(shape)
            .background(tr?.window ?: bg.copy(alpha = 0.97f), shape)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
            .border(if (tr != null) BorderStroke(1.dp, tr.border) else BorderStroke(2.dp, headerBorderBrush), shape)
            .padding(if (tr != null) 16.dp else 10.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(if (tr != null) 10.dp else 6.dp)
        ) {
            if (tr != null) {
                DialogHeading("Batch queue", "Project %02d".format(Locale.ROOT, state.targetProject), onClose = onDismiss)
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "+-- MULTI-BANK BATCH QUEUE (PRJ %02d) --+".format(Locale.ROOT, state.targetProject),
                        color = accent,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = "[X]",
                        color = fg,
                        fontFamily = FontFamily.Monospace,
                        modifier = Modifier
                            .clickable { onDismiss() }
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            Text(
                text = "ASSIGN ACTIVE KIT TO TARGET BANKS:",
                color = dim,
                fontFamily = FontFamily.Monospace,
                fontSize = 10.sp
            )

            var selectedTemplate by remember { mutableStateOf(MixtapeTemplate.TRAP_DRILL) }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "[${selectedTemplate.label}]",
                    color = accent,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 9.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f)
                        .border(1.dp, accent)
                        .clickable {
                            val list = MixtapeTemplate.entries
                            selectedTemplate = list[(list.indexOf(selectedTemplate) + 1) % list.size]
                        }
                        .padding(horizontal = 6.dp, vertical = 5.dp)
                )
                Text(
                    text = "[+${selectedTemplate.bankCount}B MIXTAPE]",
                    color = bg,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .background(accent)
                        .clickable(enabled = !state.isExporting) {
                            viewModel.autoBuildMixtapeBatch(selectedTemplate)
                        }
                        .padding(horizontal = 6.dp, vertical = 5.dp)
                )
                Text(
                    text = "[+*FAVS]",
                    color = fg,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .border(1.dp, fg)
                        .clickable(enabled = !state.isExporting) {
                            viewModel.packFavoriteVaultKitsToBatch()
                        }
                        .padding(horizontal = 6.dp, vertical = 5.dp)
                )
            }

            allBanks.chunked(5).forEach { rowBanks ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    rowBanks.forEach { bank ->
                        val queued = state.batchQueue.containsKey(bank)
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .background(if (queued) accent else bg)
                                .border(1.dp, if (queued) accent else fg)
                                .clickable(enabled = !state.isExporting) {
                                    if (state.hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    viewModel.queueActiveKitToBank(bank)
                                }
                                .padding(vertical = 6.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = if (queued) "[*$bank]" else "[+$bank]",
                                color = if (queued) bg else fg,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }

            val queueEntries = remember(state.batchQueue) { state.batchQueue.values.toList() }
            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                if (queueEntries.isEmpty()) {
                    item {
                        Text(
                            text = "(QUEUE EMPTY — TAP [+A]..[+J] TO STAGE ACTIVE KIT)",
                            color = dim,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp,
                            modifier = Modifier.padding(8.dp)
                        )
                    }
                } else {
                    items(queueEntries, key = { it.bankChar }) { entry ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, dim)
                                .padding(6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "BANK ${entry.bankChar} : [${entry.engineTag}] ${entry.genreLabel.uppercase()} #${entry.seedHex} (${entry.suggestedBpm} BPM)",
                                color = fg,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 11.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = "[REM]",
                                color = accent,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 10.sp,
                                modifier = Modifier
                                    .padding(start = 6.dp)
                                    .border(1.dp, dim)
                                    .clickable(enabled = !state.isExporting) { viewModel.removeBankFromQueue(entry.bankChar) }
                                    .padding(horizontal = 5.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
            }

            if (state.statusMessage.isNotBlank()) {
                Text(
                    text = state.statusMessage,
                    color = accent,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 9.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            var clearBatchArmed by remember { mutableStateOf(false) }
            var flashUsbArmed by remember { mutableStateOf(false) }
            LaunchedEffect(clearBatchArmed) {
                if (clearBatchArmed) {
                    kotlinx.coroutines.delay(3000L)
                    clearBatchArmed = false
                }
            }
            LaunchedEffect(flashUsbArmed) {
                if (flashUsbArmed) {
                    kotlinx.coroutines.delay(3000L)
                    flashUsbArmed = false
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                val canClearBatch = state.batchQueue.isNotEmpty() && !state.isExporting
                val canBatchWav = state.batchQueue.isNotEmpty() && !state.isExporting && state.exportWavFormats.isNotEmpty()
                val canFlashUsb = !viewModel.localFileExportOnly && state.batchQueue.isNotEmpty() && !state.isExporting &&
                    state.exportTarget != UsbExportTarget.LOCAL_SD_ZIP
                Text(
                    text = if (clearBatchArmed) "[CLEAR?]" else "[ CLEAR ]",
                    color = if (clearBatchArmed) contrastOnFill(accent, bg) else if (canClearBatch) fg else dim,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp,
                    modifier = Modifier
                        .background(if (clearBatchArmed) accent else Color.Transparent)
                        .border(1.dp, if (clearBatchArmed) accent else dim)
                        .clickable(enabled = canClearBatch) {
                            if (clearBatchArmed) {
                                clearBatchArmed = false
                                viewModel.clearBatchQueue()
                            } else {
                                clearBatchArmed = true
                            }
                        }
                        .padding(horizontal = 10.dp, vertical = 8.dp)
                )
                Text(
                    text = if (state.exportAsZip) "[ZIP]" else "[DIR]",
                    color = if (!state.isExporting) accent else dim,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp,
                    modifier = Modifier
                        .border(1.dp, if (!state.isExporting) accent else dim)
                        .clickable(enabled = !state.isExporting) { viewModel.toggleExportAsZip() }
                        .padding(horizontal = 8.dp, vertical = 8.dp)
                )
                Text(
                    text = if (state.exportAsZip) "[ BATCH ZIP ]" else "[ BATCH DIR ]",
                    color = if (canBatchWav) fg else dim,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .weight(1f)
                        .border(1.dp, if (canBatchWav) fg else dim)
                        .clickable(enabled = canBatchWav) {
                            onDismiss()
                            if (state.exportAsZip) {
                                onLaunchBatchZipExport()
                            } else {
                                onLaunchBatchUnzippedExport()
                            }
                        }
                        .padding(vertical = 8.dp),
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center
                )
                if (!viewModel.localFileExportOnly) {
                    Text(
                        text = if (flashUsbArmed) "[FLASH USB?]" else "[ FLASH USB (${state.batchQueue.size}) ]",
                        color = if (canFlashUsb) contrastOnFill(accent, bg) else dim,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .weight(1f)
                            .background(if (canFlashUsb) accent else bg)
                            .then(if (canFlashUsb) Modifier else Modifier.border(1.dp, dim))
                            .clickable(enabled = canFlashUsb) {
                                if (flashUsbArmed) {
                                    flashUsbArmed = false
                                    onDismiss()
                                    viewModel.exportBatchQueueToSp404(
                                        onNeedUsbPermission = { device ->
                                            onRequestBatchUsbPermission(device)
                                        }
                                    )
                                } else {
                                    flashUsbArmed = true
                                }
                            }
                            .padding(vertical = 8.dp),
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    )
                }
            }
        }
    }
}
