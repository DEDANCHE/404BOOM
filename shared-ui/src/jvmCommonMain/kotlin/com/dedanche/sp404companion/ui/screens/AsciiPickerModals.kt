package com.dedanche.sp404companion.ui.screens

import com.dedanche.sp404companion.ui.viewmodel.DirectRouting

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
private fun pickerSurface(bg: Color, headerBorderBrush: Brush): Modifier {
    val tr = LocalTrManagerSurface.current
    val border = if (tr != null) BorderStroke(1.dp, tr.border) else BorderStroke(2.dp, headerBorderBrush)
    return Modifier.fillMaxSize()
        .background(tr?.window ?: bg.copy(alpha = .97f))
        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
        .border(border, if (tr != null) RoundedCornerShape(6.dp) else androidx.compose.ui.graphics.RectangleShape)
        .padding(10.dp)
}

@Composable
fun AsciiScalePickerModal(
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
        modifier = pickerSurface(bg, headerBorderBrush),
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
                    fontSize = if (isDesktopPlatform) 15.sp else 12.sp,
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
                    fontSize = if (isDesktopPlatform) 14.sp else 13.sp,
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
fun AsciiGenrePickerModal(
    state: GeneratorUiState,
    fg: Color,
    bg: Color,
    dim: Color,
    accent: Color,
    prismColors: List<Color>,
    headerBorderBrush: Brush,
    viewModel: RandomPadGeneratorViewModel,
    onDismiss: () -> Unit,
    onRegisterBackHandler: (((() -> Boolean)?) -> Unit)? = null
) {
    val isPrism = prismColors.isNotEmpty()
    var chipFamily by remember(state.activeTab) { mutableStateOf<ChipDrumGenre?>(null) }
    var nesChipSubmenuOpen by remember(state.activeTab) { mutableStateOf(false) }
    var chipSearchQuery by remember(state.activeTab) { mutableStateOf("") }
    var malletInstrument by remember(state.activeTab) { mutableStateOf<MalletInstrument?>(null) }
    var vaModel by remember(state.activeTab) { mutableStateOf<VaRhythmModel?>(null) }
    var oldSubmenuMachine by remember(state.activeTab) { mutableStateOf<VintageMachineGroup?>(null) }
    val inSubmenu = (state.isChipTab && (chipFamily != null || nesChipSubmenuOpen || chipSearchQuery.isNotBlank())) ||
        (state.isMalletTab && malletInstrument != null) ||
        (state.activeTab == 0 && vaModel != null) ||
        (state.activeTab == VintageDrumSynth.TAB && oldSubmenuMachine != null)
    val returnToCategories: () -> Unit = {
        when {
            state.isChipTab && chipSearchQuery.isNotBlank() -> chipSearchQuery = ""
            state.isChipTab && chipFamily != null -> chipFamily = null
            state.isChipTab && nesChipSubmenuOpen -> nesChipSubmenuOpen = false
            state.isChipTab -> chipFamily = null
            state.isMalletTab -> malletInstrument = null
            state.activeTab == VintageDrumSynth.TAB -> oldSubmenuMachine = null
            else -> vaModel = null
        }
    }
    val currentInSubmenu by rememberUpdatedState(inSubmenu)
    val currentReturnToCategories by rememberUpdatedState(returnToCategories)
    DisposableEffect(onRegisterBackHandler) {
        onRegisterBackHandler?.invoke {
            if (currentInSubmenu) {
                currentReturnToCategories()
                true
            } else {
                false
            }
        }
        onDispose { onRegisterBackHandler?.invoke(null) }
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
    PlatformBackHandler(enabled = inSubmenu, onBack = returnToCategories)
    Box(
        modifier = pickerSurface(bg, headerBorderBrush)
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
                        3 -> "+-- SELECT HYB STYLE --+"
                        4 -> chipFamily?.let { "[STYLE] ${it.shortLabel.uppercase()}" }
                            ?: if (nesChipSubmenuOpen) "[CHIP] NES" else "[CHIP]"
                        5 -> "+-- SELECT ADDITIVE STYLE --+"
                        7 -> "+-- SELECT LATIN PERC STYLE --+"
                        12 -> "+-- SELECT PRC MEMBRANE --+"
                        17 -> "+-- SELECT AFRICAN PERC --+"
                        18 -> "+-- SELECT ASIAN PERC --+"
                        MalletBarSynth.TAB -> malletInstrument?.let { "[MLT] ${it.label.uppercase()}" } ?: "[INSTRUMENT]"
                        ReggaeSkankSynth.TAB -> "+-- SELECT SKANK INSTRUMENT --+"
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
            val lastSeed = when (state.activeTab) {
                0 -> state.drumSeedHex
                1 -> state.sub808SeedHex
                2 -> state.fmSeedHex
                3 -> state.modalSeedHex
                4 -> state.chipSeedHex
                5 -> state.additiveSeedHex
                7 -> state.percSeedHex
                12 -> state.membraneSeedHex
                17 -> state.africanPercSeedHex
                18 -> state.asianPercSeedHex
                MalletBarSynth.TAB -> state.malletSeedHex
                ReggaeSkankSynth.TAB -> state.skankSeedHex
                else -> null
            }
            if (lastSeed != null && !inSubmenu) {
                var seedText by remember(state.activeTab, lastSeed) { mutableStateOf(lastSeed.take(4)) }
                val seedValue = seedText.toIntOrNull(16)?.takeIf { seedText.length == 4 && it in 0..65535 }
                Row(Modifier.fillMaxWidth().padding(bottom = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Text("SEED #", color = dim, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                    BasicTextField(
                        value = seedText,
                        onValueChange = { input ->
                            seedText = input.uppercase().filter { it in '0'..'9' || it in 'A'..'F' }.take(4)
                        },
                        singleLine = true,
                        textStyle = androidx.compose.ui.text.TextStyle(color = fg, fontFamily = FontFamily.Monospace, fontSize = 13.sp),
                        cursorBrush = androidx.compose.ui.graphics.SolidColor(accent),
                        modifier = Modifier.weight(1f).border(1.dp, dim).padding(7.dp)
                    )
                    val enabled = seedValue != null && !state.isExporting
                    Text("ROLL CURRENT",
                        color = if (enabled) accent else dim, fontSize = 11.sp, maxLines = 1,
                        modifier = Modifier.weight(2f).border(1.dp, dim).clickable(enabled = enabled) {
                            viewModel.rollActiveKitImpl(explicitSeed = seedValue ?: return@clickable)
                            onDismiss()
                        }.padding(7.dp))
                }
            }
            if (state.isChipTab) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .border(1.dp, dim)
                            .padding(horizontal = 8.dp, vertical = 6.dp)
                    ) {
                        if (chipSearchQuery.isEmpty()) {
                            Text("FILTER 120 CHP GENRES...", color = dim, fontFamily = FontFamily.Monospace, fontSize = 11.sp)
                        }
                        androidx.compose.foundation.text.BasicTextField(
                            value = chipSearchQuery,
                            onValueChange = { chipSearchQuery = it.take(32) },
                            singleLine = true,
                            textStyle = androidx.compose.ui.text.TextStyle(color = fg, fontFamily = FontFamily.Monospace, fontSize = 11.sp),
                            cursorBrush = androidx.compose.ui.graphics.SolidColor(accent),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    if (chipSearchQuery.isNotEmpty()) {
                        Text(
                            text = "[CLR]",
                            color = dim,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 10.sp,
                            modifier = Modifier
                                .border(1.dp, dim)
                                .clickable { chipSearchQuery = "" }
                                .padding(horizontal = 6.dp, vertical = 6.dp)
                        )
                    }
                }
            }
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
                    1 -> items(viewModel.available808Genres, key = { it.name }) { genre ->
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
                    2 -> items(viewModel.availableFmGenres, key = { it.name }) { genre ->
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
                    3 -> items(viewModel.availableHybridGenres, key = { it.name }) { genre ->
                        val selected = genre == state.selectedHybridGenre
                        val itemColor = if (isPrism) fg else accent
                        Text(
                            text = "${if (selected) "(*)" else "( )"} ${genre.label.uppercase()}",
                            color = if (selected) bg else itemColor,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 13.sp,
                            modifier = Modifier.fillMaxWidth().background(if (selected) itemColor else bg).border(1.dp, dim)
                                .clickable { viewModel.selectHybridGenre(genre); onDismiss() }.padding(8.dp)
                        )
                    }
                    4 -> when {
                        chipSearchQuery.isNotBlank() -> {
                            val needle = chipSearchQuery.trim().uppercase()
                            val filtered = viewModel.availableChipGenres.filter {
                                it.label.uppercase().contains(needle) ||
                                    it.shortLabel.uppercase().contains(needle) ||
                                    (it.registerStyle?.label?.uppercase()?.contains(needle) == true)
                            }
                            items(filtered, key = { it.name }) { genre ->
                                GenrePickerRow(
                                    label = genre.label,
                                    selected = genre == state.selectedChipGenre,
                                    opensSubmenu = false, fg = fg, bg = bg, dim = dim
                                ) {
                                    viewModel.selectChipGenre(genre)
                                    onDismiss()
                                }
                            }
                        }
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
                                selected = when {
                                    isAny -> state.selectedChipGenre == ChipDrumGenre.ANY
                                    isNes -> state.selectedChipGenre.registerFamily in nesChipFamilies
                                    else -> genre.registerFamily == state.selectedChipGenre.registerFamily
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
                    5 -> items(viewModel.availableAdditiveGenres, key = { it.name }) { genre ->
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
                    7 -> items(viewModel.availablePercGenres, key = { it.name }) { genre ->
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
                    VintageDrumSynth.TAB -> {
                        val itemColor = if (isPrism) prismColors.prismAt(4) else accent
                        val selectedMachine = state.selectedVintageDrumGenre.machineGroup
                        val effectiveBank = state.selectedVintageDrumGenre.takeIf { it != VintageDrumGenre.ANY }
                            ?: state.resolvedVintageDrumGenre
                        val submenuMachine = oldSubmenuMachine
                        if (submenuMachine != null) {
                            items(
                                VintageDrumSynth.factoryBanks.filter { it.machineGroup == submenuMachine },
                                key = { it.name }
                            ) { bank ->
                                val rowLabel = bank.styleLabel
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
                                val machineBanks = VintageDrumSynth.factoryBanks.filter { it.machineGroup == machine }
                                val hasSubmenu = machineBanks.size > 1
                                GenrePickerRow(
                                    label = machine.label,
                                    selected = selectedMachine == machine,
                                    opensSubmenu = hasSubmenu, fg = itemColor, bg = bg, dim = dim
                                ) {
                                    if (hasSubmenu) {
                                        oldSubmenuMachine = machine
                                    } else {
                                        viewModel.selectVintageDrumGenre(machineBanks.first())
                                        onDismiss()
                                    }
                                }
                            }
                        }
                    }
                    12 -> items(viewModel.availableMembraneGenres, key = { it.name }) { genre ->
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
                    17 -> items(viewModel.availableAfricanPercGenres, key = { it.name }) { genre ->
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
                    18 -> items(viewModel.availableAsianPercGenres, key = { it.name }) { genre ->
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
                    ReggaeSkankSynth.TAB -> items(ReggaeSkankGenre.entries, key = { it.name }) { genre ->
                        val selected = genre == state.selectedSkankGenre
                        val itemColor = if (isPrism) prismColors.prismAt(4) else accent
                        Text(
                            text = "${if (selected) "(*)" else "( )"} ${genre.label.uppercase()}",
                            color = if (selected) bg else itemColor,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 13.sp,
                            modifier = Modifier.fillMaxWidth().background(if (selected) itemColor else bg).border(1.dp, dim)
                                .clickable { viewModel.selectSkankGenre(genre); onDismiss() }.padding(8.dp)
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
                                val title = when (machine) {
                                    VaRhythmModel.TR808 -> "TR-808"
                                    VaRhythmModel.TR909 -> "TR-909"
                                    VaRhythmModel.SDSV -> "Simmons SDS-V"
                                    VaRhythmModel.TR606 -> "TR-606"
                                    else -> "VA"
                                }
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
    val marker = if (selected) "(*)" else "( )"
    val rowInk = if (selected) contrastOnFill(fg, bg) else fg
    Row(
        modifier = Modifier.fillMaxWidth()
            .background(if (selected) fg else bg)
            .border(1.dp, dim)
            .clickable(onClick = onClick)
            .padding(8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "$marker ${label.uppercase()}",
            color = rowInk,
            fontFamily = FontFamily.Monospace,
            fontSize = if (isDesktopPlatform) 14.sp else 13.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        if (opensSubmenu) {
            Text(
                text = "[>]",
                color = rowInk,
                fontFamily = FontFamily.Monospace,
                fontSize = if (isDesktopPlatform) 13.sp else 12.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
fun AsciiExportBankModal(
    state: GeneratorUiState,
    fg: Color,
    bg: Color,
    dim: Color,
    accent: Color,
    prismColors: List<Color>,
    headerBorderBrush: Brush,
    viewModel: RandomPadGeneratorViewModel,
    onRequestUsbPermission: (UsbSamplerDevice, Char) -> Unit,
    onOpenBatchModal: () -> Unit,
    onDismiss: () -> Unit
) {
    val haptics = LocalHapticFeedback.current
    val isPrism = prismColors.isNotEmpty()
    val localSd = state.exportTarget == UsbExportTarget.LOCAL_SD_ZIP
    val hasWavSelection = state.exportWavFormats.isNotEmpty()
    Box(
        modifier = pickerSurface(bg, headerBorderBrush),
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
                        3 -> "+-- EXPORT 16 HYB PADS TO BANK --+"
                        4 -> "+-- EXPORT 16 CHIP PADS TO BANK --+"
                        5 -> "+-- EXPORT 16 ADDITIVE PADS TO BANK --+"
                        7 -> "+-- EXPORT 16 LAT PADS TO BANK --+"
                        DrumHitBank.BASS_DRUM.tab -> "+-- EXPORT 16 KICK PADS TO BANK --+"
                        DrumHitBank.SNARE_DRUM.tab -> "+-- EXPORT 16 SNARE PADS TO BANK --+"
                        DrumHitBank.COWBELL.tab -> "+-- EXPORT 16 COWBELL / BELL PADS TO BANK --+"
                        DrumHitBank.HI_HAT.tab -> "+-- EXPORT 16 HI-HAT PADS TO BANK --+"
                        DrumHitBank.HANDCLAP.tab -> "+-- EXPORT 16 HANDCLAP PADS TO BANK --+"
                        ReggaeSkankSynth.TAB -> "+-- EXPORT 16 REGGAE SKANK PADS TO BANK --+"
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

            val exportTab = viewModel.resolveExportTab(state)
            val exportState = if (exportTab == state.activeTab) state else state.copy(activeTab = exportTab)
            val estSummary = remember(
                exportState.activePads,
                exportState.exportWavFormats,
                exportState.exportStereo,
                exportState.exportAsZip,
                exportState.lastExportBank,
                hasWavSelection
            ) {
                val estBytes = exportState.estimatedExportBytes()
                val estMb = estBytes / (1024.0 * 1024.0)
                val padCount = exportState.activePads.count { !it.isEmptyCollectorSlot() && it.kitPad.pcm.isNotEmpty() }
                val normFormats = WavBitFormat.normalizeExports(exportState.exportWavFormats)
                val fmtTag = normFormats.joinToString("+") {
                    when (it) {
                        WavBitFormat.PCM_16BIT -> "16b"
                        WavBitFormat.PCM_24BIT -> "24b/96k"
                        else -> "32f/96k"
                    }
                }.ifEmpty { "USB" }
                val chTag = if (exportState.exportStereo) "STEREO" else "MONO"
                val pkgTag = if (!hasWavSelection) "USB" else if (exportState.exportAsZip) "ZIP" else "DIR"
                val lastTag = exportState.lastExportBank?.let { " • LAST:[$it]" } ?: ""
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

            val padCount = exportState.activePads.count { !it.isEmptyCollectorSlot() && it.kitPad.pcm.isNotEmpty() }
            val hasProtectedCollectorPads = exportTab == 20 &&
                exportState.activePads.any { it.collectorRecovery != null || it.collectorMemoryDeferred }
            val canExportNow = padCount > 0 && !hasProtectedCollectorPads &&
                ((!localSd && state.exportUsb404Banks) || state.exportWavFormats.isNotEmpty()) && !state.isExporting
            var directSlots by remember(state.targetProject) { mutableStateOf<DirectRouting?>(null) }
            var armedUsbBank by remember(directSlots, state.exportTarget, state.targetProject, exportState.activePads, state.exportUsb404Banks) { mutableStateOf<Char?>(null) }
            if (state.exportUsb404Banks && state.exportTarget == UsbExportTarget.DIRECT_BANK) {
                UsbPadSelection(viewModel.storage, exportState, null, directSlots) {
                    directSlots = it
                    armedUsbBank = null
                }
            }
            ExportTailHint(exportState, directSlots?.takeIf {
                !localSd && state.exportUsb404Banks && state.exportTarget == UsbExportTarget.DIRECT_BANK &&
                    state.exportWavFormats.isEmpty() && !it.isStale(exportState, null)
            }?.destinations?.keys)
            LaunchedEffect(armedUsbBank) {
                if (armedUsbBank != null) {
                    kotlinx.coroutines.delay(3000L)
                    armedUsbBank = null
                }
            }
            val triggerBankExport: (Char, Boolean) -> Unit = { bank, recordBank ->
                val doUsb = !localSd && state.exportUsb404Banks
                if (doUsb && armedUsbBank != bank) {
                    armedUsbBank = bank
                } else {
                    armedUsbBank = null
                    if (recordBank) viewModel.recordLastExportBank(bank)
                    onDismiss()
                    val doWav = hasWavSelection
                    viewModel.requestKitExport(
                        bank,
                        exportUsb = doUsb,
                        exportFile = doWav,
                        directSlots = directSlots?.takeIf { state.exportUsb404Banks && state.exportTarget == UsbExportTarget.DIRECT_BANK }
                    ) { device ->
                        onRequestUsbPermission(device, bank)
                    }
                }
            }

            val boundBank = directSlots?.scannedBank?.takeIf {
                state.exportUsb404Banks && state.exportTarget == UsbExportTarget.DIRECT_BANK
            }
            val banks = SP404_BANKS
            banks.chunked(5).forEachIndexed { rIdx, rowBanks ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    rowBanks.forEachIndexed { cIdx, bank ->
                        val bIdx = rIdx * 5 + cIdx
                        val isLastBank = state.lastExportBank == bank
                        val isArmed = armedUsbBank == bank
                        val bankEnabled = canExportNow && (boundBank == null || bank == boundBank) &&
                            (!(!localSd && state.exportUsb404Banks) || state.exportTarget != UsbExportTarget.DIRECT_BANK ||
                                directSlots?.isStale(exportState, bank) != true)
                        val bankColor = when {
                            !bankEnabled -> dim
                            isArmed || isLastBank -> accent
                            isPrism -> prismColors[bIdx % prismColors.size]
                            else -> fg
                        }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 44.dp)
                                .background(if (isArmed) accent else Color.Transparent)
                                .border(if ((isLastBank || isArmed) && canExportNow) 2.dp else 1.dp, bankColor)
                                .clickable(enabled = bankEnabled) {
                                    if (state.hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    triggerBankExport(bank, exportTab != 20)
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = when {
                                    isArmed -> "[$bank?]"
                                    isLastBank -> "[$bank*]"
                                    else -> "[$bank]"
                                },
                                color = if (isArmed) contrastOnFill(accent, bg) else bankColor,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1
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
            val canQueue = !state.isExporting && padCount > 0 && !hasProtectedCollectorPads
            banks.chunked(5).forEach { rowBanks ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    rowBanks.forEach { bank ->
                        val queued = state.batchQueue.containsKey(bank)
                        val queueBorder = if (!canQueue) dim else accent
                        Text(
                            text = if (queued) "[*$bank]" else "[+$bank]",
                            color = if (!canQueue) dim else if (queued) contrastOnFill(accent, bg) else accent,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                            modifier = Modifier
                                .weight(1f)
                                .background(if (queued && canQueue) accent else bg)
                                .border(1.dp, queueBorder)
                                .clickable(enabled = canQueue) {
                                    if (state.hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    viewModel.queueActiveKitToBank(bank)
                                }
                                .padding(horizontal = 4.dp, vertical = 5.dp)
                        )
                    }
                }
            }

            val defaultTargetBank = boundBank ?: if (exportTab == 20) {
                ('A' + state.activeCollectorBankIndex.coerceIn(0, 9))
            } else {
                state.lastExportBank ?: 'A'
            }
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = if (armedUsbBank == defaultTargetBank) "[ CONFIRM USB BANK $defaultTargetBank? ]" else "[ EXPORT NOW (BANK $defaultTargetBank) ]",
                color = if (canExportNow) contrastOnFill(accent, bg) else dim,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .background(if (canExportNow) accent else bg)
                    .then(if (canExportNow) Modifier else Modifier.border(1.dp, dim))
                    .clickable(enabled = canExportNow) {
                        if (state.hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        triggerBankExport(defaultTargetBank, exportTab != 20)
                    }
                    .padding(horizontal = 16.dp, vertical = 7.dp)
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (state.batchQueue.isNotEmpty()) {
                    Text(
                        text = "[ OPEN QUEUE (${state.batchQueue.size}) ]",
                        color = contrastOnFill(accent, bg),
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
