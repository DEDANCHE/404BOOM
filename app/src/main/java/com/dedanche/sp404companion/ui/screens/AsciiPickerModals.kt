package com.dedanche.sp404companion.ui.screens

import android.hardware.usb.UsbDevice
import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.lazy.rememberLazyListState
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
internal fun AsciiScalePickerModal(
    state: GeneratorUiState,
    fg: Color,
    bg: Color,
    dim: Color,
    accent: Color,
    headerBorderBrush: Brush,
    viewModel: RandomPadGeneratorViewModel,
    onDismiss: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(bg.copy(alpha = 0.96f))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
            .border(BorderStroke(2.dp, headerBorderBrush))
            .padding(10.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "+-- SELECT MUSICAL SCALE --+",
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
            Spacer(modifier = Modifier.height(4.dp))
            MusicalScale.entries.forEach { scale ->
                val selected = scale == state.selectedScale
                Text(
                    text = "${if (selected) "(*)" else "( )"} ${scale.label.uppercase()}",
                    color = if (selected) bg else fg,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 13.sp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(if (selected) fg else bg)
                        .border(1.dp, dim)
                        .clickable {
                            viewModel.selectScale(scale)
                            onDismiss()
                        }
                        .padding(10.dp)
                )
            }
        }
    }
}

@Composable
internal fun AsciiGenrePickerModal(
    state: GeneratorUiState,
    fg: Color,
    bg: Color,
    dim: Color,
    accent: Color,
    prismColors: List<Color>,
    headerBorderBrush: Brush,
    viewModel: RandomPadGeneratorViewModel,
    onDismiss: () -> Unit
) {
    val isPrism = prismColors.isNotEmpty()
    var chipFamily by remember { mutableStateOf<ChipDrumGenre?>(null) }
    var nesChipSubmenuOpen by remember { mutableStateOf(false) }
    var malletInstrument by remember { mutableStateOf<MalletInstrument?>(null) }
    var vaModel by remember { mutableStateOf<VaRhythmModel?>(null) }
    var oldSubmenuMachine by remember { mutableStateOf<VintageMachineGroup?>(null) }
    val inSubmenu = (state.isChipTab && (chipFamily != null || nesChipSubmenuOpen)) ||
        (state.isMalletTab && malletInstrument != null) ||
        (state.activeTab == 0 && vaModel != null) ||
        (state.activeTab == VintageDrumSynth.TAB && oldSubmenuMachine != null)
    val returnToCategories: () -> Unit = {
        when {
            state.isChipTab && chipFamily != null -> chipFamily = null
            state.isChipTab && nesChipSubmenuOpen -> nesChipSubmenuOpen = false
            state.isChipTab -> chipFamily = null
            state.isMalletTab -> malletInstrument = null
            state.activeTab == VintageDrumSynth.TAB -> oldSubmenuMachine = null
            else -> vaModel = null
        }
    }
    val rootListState = rememberLazyListState()
    val malletListState = key(malletInstrument) { rememberLazyListState() }
    val chipListState = key(chipFamily) { rememberLazyListState() }
    val nesChipListState = key(nesChipSubmenuOpen) { rememberLazyListState() }
    val vaListState = key(vaModel) { rememberLazyListState() }
    val oldSubmenuListState = key(oldSubmenuMachine) { rememberLazyListState() }
    val nesChipFamilies = remember(viewModel.availableChipGenres) {
        viewModel.availableChipGenres.filter {
            it.registerStyle == RegisterChipStyle.ORIGINAL && it.label.startsWith("NES ")
        }
    }
    val rootChipFamilies = remember(viewModel.availableChipGenres) {
        listOf(ChipDrumGenre.ANY) + viewModel.availableChipGenres.filter {
            it.registerStyle == RegisterChipStyle.ORIGINAL &&
                (!it.label.startsWith("NES ") || it == ChipDrumGenre.NES_NTSC)
        }
    }
    val malletPresets = remember(viewModel.availableMalletGenres) {
        viewModel.availableMalletGenres.filter { it != MalletGenre.ANY }.groupBy { checkNotNull(it.instrument) }
    }
    val vaPresets = remember(viewModel.availableDrumGenres) {
        viewModel.availableDrumGenres.groupBy { it.rhythmModel }
    }
    BackHandler(enabled = inSubmenu, onBack = returnToCategories)
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(bg.copy(alpha = 0.96f))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
            .border(BorderStroke(2.dp, headerBorderBrush))
            .padding(10.dp)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = when (state.activeTab) {
                        1 -> "+-- SELECT 808 BASS GENRE --+"
                        2 -> "+-- SELECT FM DRUM GENRE --+"
                        3 -> "+-- SELECT MODAL STYLE --+"
                        4 -> chipFamily?.let { "[STYLE] ${it.shortLabel.uppercase()}" }
                            ?: if (nesChipSubmenuOpen) "[CHIP] NES" else "[CHIP]"
                        5 -> "+-- SELECT ADDITIVE STYLE --+"
                        7 -> "+-- SELECT LATIN PERC STYLE --+"
                        21 -> "+-- SELECT SFX STYLE --+"
                        12 -> "+-- SELECT PRC MEMBRANE --+"
                        17 -> "+-- SELECT AFRICAN PERC --+"
                        18 -> "+-- SELECT ASIAN PERC --+"
                        MalletBarSynth.TAB -> malletInstrument?.let { "[MLT] ${it.label.uppercase()}" } ?: "[INSTRUMENT]"
                        VintageDrumSynth.TAB -> oldSubmenuMachine?.let { "[OLD] ${it.shortLabel.uppercase()}" } ?: "[OLD] MACHINE"
                        else -> vaModel?.let { "[VA] ${it.label}" } ?: "[VA] MACHINE"
                    },
                    color = accent,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (inSubmenu) {
                        Text(
                            text = "[<]",
                            color = fg,
                            fontFamily = FontFamily.Monospace,
                            modifier = Modifier
                                .clickable(onClick = returnToCategories)
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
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
            Spacer(modifier = Modifier.height(8.dp))
            LazyColumn(
                modifier = Modifier.weight(1f),
                state = when {
                    state.isMalletTab && malletInstrument != null -> malletListState
                    state.isChipTab && chipFamily != null -> chipListState
                    state.isChipTab && nesChipSubmenuOpen -> nesChipListState
                    state.activeTab == 0 && vaModel != null -> vaListState
                    state.activeTab == VintageDrumSynth.TAB && oldSubmenuMachine != null -> oldSubmenuListState
                    else -> rootListState
                },
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                when (state.activeTab) {
                    1 -> items(viewModel.available808Genres) { genre ->
                        val selected = genre == state.selected808Genre
                        val itemColor = if (isPrism) fg else accent
                        Text(
                            text = "${if (selected) "(*)" else "( )"} ${genre.label.uppercase()}",
                            color = if (selected) bg else itemColor,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 13.sp,
                            modifier = Modifier.fillMaxWidth().background(if (selected) itemColor else bg).border(1.dp, dim)
                                .clickable { viewModel.select808Genre(genre); onDismiss() }.padding(8.dp)
                        )
                    }
                    2 -> items(viewModel.availableFmGenres) { genre ->
                        val selected = genre == state.selectedFmGenre
                        Text(
                            text = "${if (selected) "(*)" else "( )"} ${genre.label.uppercase()}",
                            color = if (selected) bg else fg,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 13.sp,
                            modifier = Modifier.fillMaxWidth().background(if (selected) fg else bg).border(1.dp, dim)
                                .clickable { viewModel.selectFmGenre(genre); onDismiss() }.padding(8.dp)
                        )
                    }
                    3 -> items(viewModel.availableModalGenres) { genre ->
                        val selected = genre == state.selectedModalGenre
                        val itemColor = if (isPrism) fg else accent
                        Text(
                            text = "${if (selected) "(*)" else "( )"} ${genre.label.uppercase()}",
                            color = if (selected) bg else itemColor,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 13.sp,
                            modifier = Modifier.fillMaxWidth().background(if (selected) itemColor else bg).border(1.dp, dim)
                                .clickable { viewModel.selectModalGenre(genre); onDismiss() }.padding(8.dp)
                        )
                    }
                    4 -> when {
                        chipFamily != null -> items(
                            viewModel.availableChipGenres.filter { it.registerFamily == chipFamily },
                            key = { it.name }
                        ) { genre ->
                            GenrePickerRow(
                                label = checkNotNull(genre.registerStyle).label,
                                selected = genre == state.selectedChipGenre,
                                opensSubmenu = false, fg = fg, bg = bg, dim = dim
                            ) {
                                viewModel.selectChipGenre(genre)
                                onDismiss()
                            }
                        }
                        nesChipSubmenuOpen -> items(nesChipFamilies, key = { it.name }) { genre ->
                            GenrePickerRow(
                                label = genre.label.removePrefix("NES ").removePrefix("Nintendo "),
                                selected = genre == state.selectedChipGenre.registerFamily,
                                opensSubmenu = true, fg = fg, bg = bg, dim = dim
                            ) {
                                chipFamily = genre
                            }
                        }
                        else -> items(rootChipFamilies, key = { it.name }) { genre ->
                            val isAny = genre == ChipDrumGenre.ANY
                            val isNes = genre == ChipDrumGenre.NES_NTSC
                            GenrePickerRow(
                                label = if (isNes) "NES" else genre.label,
                                selected = if (isAny) {
                                    state.selectedChipGenre == ChipDrumGenre.ANY
                                } else {
                                    genre.registerFamily == state.selectedChipGenre.registerFamily
                                },
                                opensSubmenu = !isAny, fg = fg, bg = bg, dim = dim
                            ) {
                                when {
                                    isAny -> {
                                        viewModel.selectChipGenre(ChipDrumGenre.ANY)
                                        onDismiss()
                                    }
                                    isNes -> nesChipSubmenuOpen = true
                                    else -> chipFamily = genre
                                }
                            }
                        }
                    }
                    5 -> items(viewModel.availableAdditiveGenres) { genre ->
                        val selected = genre == state.selectedAdditiveGenre
                        val itemColor = if (isPrism) fg else accent
                        Text(
                            text = "${if (selected) "(*)" else "( )"} ${genre.label.uppercase()}",
                            color = if (selected) bg else itemColor,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 13.sp,
                            modifier = Modifier.fillMaxWidth().background(if (selected) itemColor else bg).border(1.dp, dim)
                                .clickable { viewModel.selectAdditiveGenre(genre); onDismiss() }.padding(8.dp)
                        )
                    }
                    7 -> items(viewModel.availablePercGenres) { genre ->
                        val selected = genre == state.selectedPercGenre
                        val itemColor = if (isPrism) prismColors.prismAt(1) else accent
                        Text(
                            text = "${if (selected) "(*)" else "( )"} ${genre.label.uppercase()}",
                            color = if (selected) bg else itemColor,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 13.sp,
                            modifier = Modifier.fillMaxWidth().background(if (selected) itemColor else bg).border(1.dp, dim)
                                .clickable { viewModel.selectPercGenre(genre); onDismiss() }.padding(8.dp)
                        )
                    }
                    21 -> items(viewModel.availableSfx2Genres) { genre ->
                        val selected = genre == state.selectedSfx2Genre
                        val itemColor = if (isPrism) prismColors.prismAt(4) else accent
                        Text(
                            text = "${if (selected) "(*)" else "( )"} ${genre.label.uppercase()}",
                            color = if (selected) bg else itemColor,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 13.sp,
                            modifier = Modifier.fillMaxWidth().background(if (selected) itemColor else bg).border(1.dp, dim)
                                .clickable { viewModel.selectSfx2Genre(genre); onDismiss() }.padding(8.dp)
                        )
                    }
                    VintageDrumSynth.TAB -> {
                        val itemColor = if (isPrism) prismColors.prismAt(4) else accent
                        val selectedMachine =
                            state.selectedVintageDrumGenre.machineGroup ?: state.resolvedVintageDrumGenre.machineGroup
                        val effectiveBank = state.selectedVintageDrumGenre.takeIf { it != VintageDrumGenre.ANY }
                            ?: state.resolvedVintageDrumGenre
                        val submenuMachine = oldSubmenuMachine
                        if (submenuMachine != null) {
                            items(
                                VintageDrumSynth.menuBanksFor(submenuMachine),
                                key = { it.name }
                            ) { bank ->
                                val rowLabel = if (submenuMachine == VintageMachineGroup.RX5 && !bank.isModern) {
                                    bank.label.removePrefix("Yamaha RX5 — ")
                                } else {
                                    bank.styleLabel
                                }
                                GenrePickerRow(
                                    label = rowLabel,
                                    selected = effectiveBank == bank,
                                    opensSubmenu = false, fg = itemColor, bg = bg, dim = dim
                                ) {
                                    viewModel.selectVintageDrumGenre(bank)
                                    onDismiss()
                                }
                            }
                        } else {
                            val machines = VintageDrumSynth.factoryBanks.mapNotNull { it.machineGroup }.distinct()
                            item(key = VintageDrumGenre.ANY.name) {
                                GenrePickerRow(
                                    label = VintageDrumGenre.ANY.shortLabel,
                                    selected = state.selectedVintageDrumGenre == VintageDrumGenre.ANY,
                                    opensSubmenu = false, fg = itemColor, bg = bg, dim = dim
                                ) {
                                    viewModel.selectVintageDrumGenre(VintageDrumGenre.ANY)
                                    onDismiss()
                                }
                            }
                            items(machines, key = { it.name }) { machine ->
                                GenrePickerRow(
                                    label = machine.label,
                                    selected = selectedMachine == machine,
                                    opensSubmenu = true, fg = itemColor, bg = bg, dim = dim
                                ) {
                                    oldSubmenuMachine = machine
                                }
                            }
                        }
                    }
                    12 -> items(viewModel.availableMembraneGenres) { genre ->
                        val selected = genre == state.selectedMembraneGenre
                        val itemColor = if (isPrism) prismColors.prismAt(2) else fg
                        Text(
                            text = "${if (selected) "(*)" else "( )"} ${genre.label.uppercase()}",
                            color = if (selected) bg else itemColor,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 13.sp,
                            modifier = Modifier.fillMaxWidth().background(if (selected) itemColor else bg).border(1.dp, dim)
                                .clickable { viewModel.selectMembraneGenre(genre); onDismiss() }.padding(8.dp)
                        )
                    }
                    17 -> items(viewModel.availableAfricanPercGenres) { genre ->
                        val selected = genre == state.selectedAfricanPercGenre
                        val itemColor = if (isPrism) prismColors.prismAt(1) else accent
                        Text(
                            text = "${if (selected) "(*)" else "( )"} ${genre.label.uppercase()}",
                            color = if (selected) bg else itemColor,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 13.sp,
                            modifier = Modifier.fillMaxWidth().background(if (selected) itemColor else bg).border(1.dp, dim)
                                .clickable { viewModel.selectAfricanPercGenre(genre); onDismiss() }.padding(8.dp)
                        )
                    }
                    18 -> items(viewModel.availableAsianPercGenres) { genre ->
                        val selected = genre == state.selectedAsianPercGenre
                        val itemColor = if (isPrism) prismColors.prismAt(2) else fg
                        Text(
                            text = "${if (selected) "(*)" else "( )"} ${genre.label.uppercase()}",
                            color = if (selected) bg else itemColor,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 13.sp,
                            modifier = Modifier.fillMaxWidth().background(if (selected) itemColor else bg).border(1.dp, dim)
                                .clickable { viewModel.selectAsianPercGenre(genre); onDismiss() }.padding(8.dp)
                        )
                    }
                    MalletBarSynth.TAB -> {
                        val itemColor = if (isPrism) prismColors.prismAt(3) else accent
                        val instrument = malletInstrument
                        if (instrument == null) {
                            item(key = MalletGenre.ANY.name) {
                                GenrePickerRow(
                                    label = MalletGenre.ANY.label, selected = state.selectedMalletGenre == MalletGenre.ANY,
                                    opensSubmenu = false, fg = itemColor, bg = bg, dim = dim
                                ) {
                                    viewModel.selectMalletGenre(MalletGenre.ANY)
                                    onDismiss()
                                }
                            }
                            items(malletPresets.keys.toList(), key = { it.name }) { item ->
                                GenrePickerRow(
                                    label = item.label, selected = state.selectedMalletGenre.instrument == item,
                                    opensSubmenu = true, fg = itemColor, bg = bg, dim = dim
                                ) { malletInstrument = item }
                            }
                        } else {
                            items(malletPresets[instrument].orEmpty(), key = { it.name }) { genre ->
                                GenrePickerRow(
                                    label = genre.label, selected = state.selectedMalletGenre == genre,
                                    opensSubmenu = false, fg = itemColor, bg = bg, dim = dim
                                ) {
                                    viewModel.selectMalletGenre(genre)
                                    onDismiss()
                                }
                            }
                        }
                    }
                    else -> {
                        val model = vaModel
                        if (model == null) {
                            item(key = KitFlavor.RANDOM.name) {
                                GenrePickerRow(
                                    label = KitFlavor.RANDOM.shortLabel, selected = state.selectedDrumGenre == KitFlavor.RANDOM,
                                    opensSubmenu = false, fg = fg, bg = bg, dim = dim
                                ) {
                                    viewModel.selectDrumGenre(KitFlavor.RANDOM)
                                    onDismiss()
                                }
                            }
                            items(vaPresets.keys.toList(), key = { it.name }) { machine ->
                                val title = if (machine == VaRhythmModel.TR808) "TR-808" else "TR-909"
                                GenrePickerRow(
                                    label = "${machine.label} · $title", selected = state.selectedDrumGenre.rhythmModel == machine,
                                    opensSubmenu = true, fg = fg, bg = bg, dim = dim
                                ) { vaModel = machine }
                            }
                        } else {
                            items(vaPresets[model].orEmpty(), key = { it.name }) { genre ->
                                GenrePickerRow(
                                    label = genre.label, selected = state.selectedDrumGenre == genre,
                                    opensSubmenu = false, fg = fg, bg = bg, dim = dim
                                ) {
                                    viewModel.selectDrumGenre(genre)
                                    onDismiss()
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
private fun GenrePickerRow(
    label: String, selected: Boolean, opensSubmenu: Boolean,
    fg: Color, bg: Color, dim: Color, onClick: () -> Unit
) {
    val marker = when {
        selected -> "(*)"
        opensSubmenu -> "[>]"
        else -> "( )"
    }
    Text(
        text = "$marker ${label.uppercase()}",
        color = if (selected) bg else fg,
        fontFamily = FontFamily.Monospace,
        fontSize = 13.sp,
        modifier = Modifier.fillMaxWidth()
            .background(if (selected) fg else bg)
            .border(1.dp, dim)
            .clickable(onClick = onClick)
            .padding(8.dp)
    )
}

@Composable
internal fun AsciiExportBankModal(
    state: GeneratorUiState,
    fg: Color,
    bg: Color,
    dim: Color,
    accent: Color,
    prismColors: List<Color>,
    headerBorderBrush: Brush,
    viewModel: RandomPadGeneratorViewModel,
    onRequestUsbPermission: (UsbDevice, Char) -> Unit,
    onOpenBatchModal: () -> Unit,
    onDismiss: () -> Unit
) {
    val haptics = LocalHapticFeedback.current
    val isPrism = prismColors.isNotEmpty()
    val localSd = state.exportTarget == UsbExportTarget.LOCAL_SD_ZIP
    val hasWavSelection = state.exportWavFormats.isNotEmpty()
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(bg.copy(alpha = 0.97f))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
            .border(BorderStroke(2.dp, headerBorderBrush))
            .padding(10.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = when (state.activeTab) {
                        1 -> "+-- EXPORT 16 808s TO BANK --+"
                        2 -> "+-- EXPORT 16 FM PADS TO BANK --+"
                        3 -> "+-- EXPORT 16 MODAL PADS TO BANK --+"
                        4 -> "+-- EXPORT 16 CHIP PADS TO BANK --+"
                        5 -> "+-- EXPORT 16 ADDITIVE PADS TO BANK --+"
                        7 -> "+-- EXPORT 16 LAT PADS TO BANK --+"
                        21 -> "+-- EXPORT 16 SFX PADS TO BANK --+"
                        CuicaBank.TAB -> "+-- EXPORT 16 CUÍCA PADS TO BANK --+"
                        ClavesGuiroBank.TAB -> "+-- EXPORT 16 CLAVES / GÜIRO PADS TO BANK --+"
                        DrumHitBank.BASS_DRUM.tab -> "+-- EXPORT 16 KICK PADS TO BANK --+"
                        DrumHitBank.SNARE_DRUM.tab -> "+-- EXPORT 16 SNARE PADS TO BANK --+"
                        DrumHitBank.COWBELL.tab -> "+-- EXPORT 16 COWBELL / BELL PADS TO BANK --+"
                        DrumHitBank.HI_HAT.tab -> "+-- EXPORT 16 HI-HAT PADS TO BANK --+"
                        DrumHitBank.HANDCLAP.tab -> "+-- EXPORT 16 HANDCLAP PADS TO BANK --+"
                        12 -> "+-- EXPORT 16 PRC PADS TO BANK --+"
                        17 -> "+-- EXPORT 16 AFR PADS TO BANK --+"
                        18 -> "+-- EXPORT 16 ASI PADS TO BANK --+"
                        MalletBarSynth.TAB -> "+-- EXPORT 16 MALLET PADS TO BANK --+"
                        VintageDrumSynth.TAB -> "+-- EXPORT 16 OLD VINTAGE PADS TO BANK --+"
                        20 -> "+-- EXPORT [PADS] BANK ${state.activeCollectorBankIndex + 1} --+"
                        else -> "+-- EXPORT 16 VA PADS TO BANK --+"
                    },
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

            // Multi-select Checkboxes: USB 404 Banks + 16-bit / 24-bit + ZIP or Not
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, dim)
                    .padding(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                if (!localSd) {
                    AsciiExportCheckboxRow(
                        checked = state.exportUsb404Banks,
                        label = if (state.exportTarget == UsbExportTarget.SD_IMPORT_DIR) "USB TO SP-404 SD /IMPORT"
                            else "USB 404 BANKS (PRJ %02d)".format(Locale.ROOT, state.targetProject),
                        tag = if (state.usbConnected) "[404 OK]" else "[USB]",
                        fg = fg,
                        bg = bg,
                        accent = accent,
                        dim = dim,
                        enabled = !state.isExporting
                    ) {
                        if (state.hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        viewModel.toggleExportUsb404Banks()
                    }
                }

                WavBitFormat.exportFormats.forEach { fmt ->
                    val isChecked = fmt in state.exportWavFormats
                    AsciiExportCheckboxRow(
                        checked = isChecked,
                        label = fmt.label,
                        tag = "[WAV]",
                        fg = fg,
                        bg = bg,
                        accent = accent,
                        dim = dim,
                        enabled = !state.isExporting
                    ) {
                        if (state.hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        viewModel.toggleExportWavFormat(fmt)
                    }
                }

                Spacer(modifier = Modifier.height(2.dp))

                AsciiExportCheckboxRow(
                    checked = state.exportAsZip,
                    label = if (state.exportAsZip) "ZIP ARCHIVE (.ZIP)" else "NO ZIP (RAW WAV FOLDER)",
                    tag = if (state.exportAsZip) "[ZIP]" else "[DIR]",
                    fg = fg,
                    bg = bg,
                    accent = accent,
                    dim = dim,
                    enabled = hasWavSelection && !state.isExporting
                ) {
                    if (state.hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    viewModel.toggleExportAsZip()
                }

                AsciiExportCheckboxRow(
                    checked = state.exportStereo,
                    label = if (state.exportStereo) "STEREO (ALL ENGINES)" else "MONO (1CH)",
                    tag = if (state.exportStereo) "[STR]" else "[MNO]",
                    fg = fg,
                    bg = bg,
                    accent = accent,
                    dim = dim,
                    enabled = !state.isExporting
                ) {
                    if (state.hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    viewModel.toggleExportStereo()
                }
            }

            if (hasWavSelection && !state.exportAsZip) {
                Text(
                    text = "ON THE SD CARD, OPEN OR CREATE IMPORT, THEN TAP USE THIS FOLDER.",
                    color = dim,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 10.sp
                )
            }

            val estSummary = remember(
                state.activePads,
                state.exportWavFormats,
                state.exportStereo,
                state.exportAsZip,
                state.lastExportBank,
                hasWavSelection
            ) {
                val estBytes = state.estimatedExportBytes()
                val estMb = estBytes / (1024.0 * 1024.0)
                val padCount = state.activePads.count { !it.isEmptyCollectorSlot() && it.kitPad.pcm.isNotEmpty() }
                val normFormats = WavBitFormat.normalizeExports(state.exportWavFormats)
                val fmtTag = normFormats.joinToString("+") {
                    when (it) {
                        WavBitFormat.PCM_16BIT -> "16b"
                        WavBitFormat.PCM_24BIT -> "24b/96k"
                        else -> "32f/96k"
                    }
                }.ifEmpty { "USB" }
                val chTag = if (state.exportStereo) "STEREO" else "MONO"
                val pkgTag = if (!hasWavSelection) "USB" else if (state.exportAsZip) "ZIP" else "DIR"
                val lastTag = state.lastExportBank?.let { " • LAST:[$it]" } ?: ""
                if (estBytes == 0L) {
                    val modeTag = if (localSd) "SD .ZIP" else "USB .SMP"
                    "EST: %s • %s • %dP%s".format(Locale.ROOT, modeTag, chTag, padCount, lastTag)
                } else {
                    "EST: ~%.2f MB • %s • %s • %s • %dP%s".format(Locale.ROOT, estMb, fmtTag, chTag, pkgTag, padCount, lastTag)
                }
            }
            Text(
                text = estSummary,
                color = accent,
                fontFamily = FontFamily.Monospace,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold
            )

            Text(
                text = "SELECT TARGET BANK (A..J):",
                color = dim,
                fontFamily = FontFamily.Monospace,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold
            )

            val canExportNow = ((!localSd && state.exportUsb404Banks) || state.exportWavFormats.isNotEmpty()) && !state.isExporting
            val triggerBankExport: (Char, Boolean) -> Unit = { bank, recordBank ->
                if (recordBank) viewModel.recordLastExportBank(bank)
                onDismiss()
                val doUsb = !localSd && state.exportUsb404Banks
                val doWav = hasWavSelection
                viewModel.requestKitExport(bank, exportUsb = doUsb, exportFile = doWav) { device ->
                    onRequestUsbPermission(device, bank)
                }
            }

            val banks = SP404_BANKS
            banks.chunked(5).forEachIndexed { rIdx, rowBanks ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    rowBanks.forEachIndexed { cIdx, bank ->
                        val bIdx = rIdx * 5 + cIdx
                        val isLastBank = state.lastExportBank == bank
                        val bankColor = if (!canExportNow) dim else if (isLastBank) accent else if (isPrism) prismColors[bIdx % prismColors.size] else fg
                        Box(
                            modifier = Modifier
                                .size(50.dp)
                                .border(if (isLastBank && canExportNow) 2.dp else 1.dp, bankColor)
                                .clickable(enabled = canExportNow) {
                                    if (state.hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    triggerBankExport(bank, true)
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = if (isLastBank) "[$bank*]" else "[$bank]",
                                color = bankColor,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = "QUEUE FOR MULTI-BANK BATCH:",
                color = accent,
                fontFamily = FontFamily.Monospace,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold
            )
            banks.chunked(5).forEach { rowBanks ->
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    rowBanks.forEach { bank ->
                        val queued = state.batchQueue.containsKey(bank)
                        val queueBorder = if (state.isExporting) dim else accent
                        Text(
                            text = if (queued) "[*$bank]" else "[+$bank]",
                            color = if (state.isExporting) dim else if (queued) bg else accent,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier
                                .background(if (queued && !state.isExporting) accent else bg)
                                .border(1.dp, queueBorder)
                                .clickable(enabled = !state.isExporting) {
                                    if (state.hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    viewModel.queueActiveKitToBank(bank)
                                }
                                .padding(horizontal = 7.dp, vertical = 3.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "[ EXPORT NOW ]",
                color = if (canExportNow) bg else dim,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .background(if (canExportNow) accent else bg)
                    .then(if (canExportNow) Modifier else Modifier.border(1.dp, dim))
                    .clickable(enabled = canExportNow) {
                        if (state.hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        val targetBank = if (state.activeTab == 20) {
                            ('A' + state.activeCollectorBankIndex.coerceIn(0, 9))
                        } else {
                            state.lastExportBank ?: 'A'
                        }
                        triggerBankExport(targetBank, state.activeTab != 20)
                    }
                    .padding(horizontal = 16.dp, vertical = 7.dp)
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (state.batchQueue.isNotEmpty()) {
                    Text(
                        text = "[ OPEN QUEUE (${state.batchQueue.size}) ]",
                        color = bg,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .background(accent)
                            .clickable {
                                onDismiss()
                                onOpenBatchModal()
                            }
                            .padding(horizontal = 12.dp, vertical = 7.dp)
                    )
                }
                Text(
                    text = "[ CANCEL ]",
                    color = fg,
                    fontFamily = FontFamily.Monospace,
                    modifier = Modifier
                        .border(1.dp, dim)
                        .clickable { onDismiss() }
                        .padding(horizontal = 16.dp, vertical = 7.dp)
                )
            }
        }
    }
}
