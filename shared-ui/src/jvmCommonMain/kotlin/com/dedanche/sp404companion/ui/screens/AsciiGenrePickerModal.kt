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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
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

private data class GenreSearchEntry(
    val key: String,
    val label: String,
    val selected: Boolean,
    val onSelect: () -> Unit
)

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
    var searchQuery by remember(state.activeTab) { mutableStateOf("") }
    var highlightedIndex by remember(state.activeTab, searchQuery) { mutableStateOf(0) }
    var malletInstrument by remember(state.activeTab) { mutableStateOf<MalletInstrument?>(null) }
    var vaModel by remember(state.activeTab) { mutableStateOf<VaRhythmModel?>(null) }
    var oldSubmenuMachine by remember(state.activeTab) { mutableStateOf<VintageMachineGroup?>(null) }
    val showSearch = state.activeTab != ReggaeSkankSynth.TAB && state.activeTab != SfxSynth.TAB && state.activeTab != ArcadeSynth.TAB && state.activeTab != GlitchSynth.TAB
    val inSubmenu = (searchQuery.isNotBlank()) ||
        (state.isChipTab && (chipFamily != null || nesChipSubmenuOpen)) ||
        (state.isMalletTab && malletInstrument != null) ||
        (state.activeTab == 0 && vaModel != null) ||
        (state.activeTab == VintageDrumSynth.TAB && oldSubmenuMachine != null)
    val returnToCategories: () -> Unit = {
        when {
            searchQuery.isNotBlank() -> searchQuery = ""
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
    val allSearchEntries = remember(
        state.activeTab, state.selectedDrumGenre, state.selected808Genre, state.selectedFmGenre,
        state.selectedHybridGenre, state.selectedChipGenre, state.selectedAdditiveGenre,
        state.selectedPercGenre, state.selectedVintageDrumGenre, state.selectedMembraneGenre,
        state.selectedAfricanPercGenre, state.selectedAsianPercGenre, state.selectedMalletGenre
    ) {
        when (state.activeTab) {
            0 -> listOf(
                GenreSearchEntry(KitFlavor.RANDOM.name, KitFlavor.RANDOM.label, state.selectedDrumGenre == KitFlavor.RANDOM) {
                    viewModel.selectDrumGenre(KitFlavor.RANDOM); onDismiss()
                }
            ) + viewModel.availableDrumGenres.map { g ->
                GenreSearchEntry(g.name, "${g.rhythmModel.label} · ${g.label}", g == state.selectedDrumGenre) {
                    viewModel.selectDrumGenre(g); onDismiss()
                }
            }
            1 -> viewModel.available808Genres.map { g ->
                GenreSearchEntry(g.name, g.label, g == state.selected808Genre) {
                    viewModel.select808Genre(g); onDismiss()
                }
            }
            2 -> viewModel.availableFmGenres.map { g ->
                val searchLabel = if (g.tagline.isNotEmpty()) "${g.label} · ${g.tagline}" else g.label
                GenreSearchEntry(g.name, searchLabel, g == state.selectedFmGenre) {
                    viewModel.selectFmGenre(g); onDismiss()
                }
            }
            3 -> viewModel.availableHybridGenres.map { g ->
                GenreSearchEntry(g.name, g.label, g == state.selectedHybridGenre) {
                    viewModel.selectHybridGenre(g); onDismiss()
                }
            }
            4 -> viewModel.availableChipGenres.map { g ->
                GenreSearchEntry(
                    g.name,
                    listOfNotNull(g.label, g.registerStyle?.label?.takeIf { it != g.label }).joinToString(" · "),
                    g == state.selectedChipGenre
                ) { viewModel.selectChipGenre(g); onDismiss() }
            }
            5 -> viewModel.availableAdditiveGenres.map { g ->
                GenreSearchEntry(g.name, g.label, g == state.selectedAdditiveGenre) {
                    viewModel.selectAdditiveGenre(g); onDismiss()
                }
            }
            7 -> viewModel.availablePercGenres.map { g ->
                GenreSearchEntry(g.name, g.label, g == state.selectedPercGenre) {
                    viewModel.selectPercGenre(g); onDismiss()
                }
            }
            VintageDrumSynth.TAB -> VintageDrumSynth.factoryBanks.map { b ->
                GenreSearchEntry(b.name, "${b.machineGroup?.shortLabel ?: "OLD"} · ${b.styleLabel}", b == state.selectedVintageDrumGenre) {
                    viewModel.selectVintageDrumGenre(b); onDismiss()
                }
            }
            12 -> viewModel.availableMembraneGenres.map { g ->
                GenreSearchEntry(g.name, g.label, g == state.selectedMembraneGenre) {
                    viewModel.selectMembraneGenre(g); onDismiss()
                }
            }
            17 -> viewModel.availableAfricanPercGenres.map { g ->
                GenreSearchEntry(g.name, g.label, g == state.selectedAfricanPercGenre) {
                    viewModel.selectAfricanPercGenre(g); onDismiss()
                }
            }
            18 -> viewModel.availableAsianPercGenres.map { g ->
                GenreSearchEntry(g.name, g.label, g == state.selectedAsianPercGenre) {
                    viewModel.selectAsianPercGenre(g); onDismiss()
                }
            }
            MalletBarSynth.TAB -> viewModel.availableMalletGenres.map { g ->
                GenreSearchEntry(g.name, listOfNotNull(g.instrument?.label, g.label).joinToString(" · "), g == state.selectedMalletGenre) {
                    viewModel.selectMalletGenre(g); onDismiss()
                }
            }
            else -> emptyList()
        }
    }
    val filteredEntries = remember(allSearchEntries, searchQuery) {
        val needle = searchQuery.trim().uppercase()
        if (needle.isEmpty()) emptyList()
        else allSearchEntries.filter { it.label.uppercase().contains(needle) || it.key.uppercase().contains(needle) }
    }
    val searchListState = key(searchQuery) { rememberLazyListState() }
    val safeHighlight = if (filteredEntries.isEmpty()) 0 else highlightedIndex.coerceIn(0, filteredEntries.lastIndex)
    val navScope = rememberCoroutineScope()
    PlatformBackHandler(enabled = inSubmenu, onBack = returnToCategories)
    Box(
        modifier = pickerSurface(bg, headerBorderBrush).onPreviewKeyEvent { event ->
            if (event.type != KeyEventType.KeyDown || searchQuery.isBlank() || filteredEntries.isEmpty()) return@onPreviewKeyEvent false
            when (event.key) {
                Key.DirectionDown -> {
                    val next = (safeHighlight + 1).coerceAtMost(filteredEntries.lastIndex)
                    highlightedIndex = next
                    navScope.launch { searchListState.scrollToItem(next) }
                    true
                }
                Key.DirectionUp -> {
                    val prev = (safeHighlight - 1).coerceAtLeast(0)
                    highlightedIndex = prev
                    navScope.launch { searchListState.scrollToItem(prev) }
                    true
                }
                Key.Enter, Key.NumPadEnter -> {
                    filteredEntries[safeHighlight].onSelect()
                    true
                }
                else -> false
            }
        }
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
                        SfxSynth.TAB -> "+-- SELECT FX1 SFX --+"
                        ArcadeSynth.TAB -> "+-- SELECT 8-BIT ARCADE --+"
                        GlitchSynth.TAB -> "+-- SELECT GLITCH / MODEM --+"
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
                SfxSynth.TAB -> state.sfxSeedHex
                ArcadeSynth.TAB -> state.arcadeSeedHex
                GlitchSynth.TAB -> state.glitchSeedHex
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
            if (showSearch && allSearchEntries.isNotEmpty()) {
                val searchHint = if (isDesktopPlatform) "FILTER ${allSearchEntries.size} GENRES... (↑/↓ ENTER)"
                    else "FILTER ${allSearchEntries.size} GENRES..."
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
                        if (searchQuery.isEmpty()) {
                            Text(searchHint, color = dim, fontFamily = FontFamily.Monospace, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        BasicTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it.take(32) },
                            singleLine = true,
                            textStyle = TextStyle(color = fg, fontFamily = FontFamily.Monospace, fontSize = 11.sp),
                            cursorBrush = SolidColor(accent),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    if (searchQuery.isNotEmpty()) {
                        Text(
                            text = "[CLR]",
                            color = dim,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 10.sp,
                            modifier = Modifier
                                .border(1.dp, dim)
                                .clickable { searchQuery = "" }
                                .padding(horizontal = 6.dp, vertical = 6.dp)
                        )
                    }
                }
            }
            LazyColumn(
                modifier = Modifier.weight(1f),
                state = when {
                    searchQuery.isNotBlank() -> searchListState
                    state.isMalletTab && malletInstrument != null -> malletListState
                    state.isChipTab && chipFamily != null -> chipListState
                    state.isChipTab && nesChipSubmenuOpen -> nesChipListState
                    state.activeTab == 0 && vaModel != null -> vaListState
                    state.activeTab == VintageDrumSynth.TAB && oldSubmenuMachine != null -> oldSubmenuListState
                    else -> rootListState
                },
                contentPadding = PaddingValues(bottom = 4.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                if (searchQuery.isNotBlank()) {
                    if (filteredEntries.isEmpty()) {
                        item(key = "no-match") {
                            Text(
                                "NO MATCH FOR \"${searchQuery.trim().uppercase()}\"",
                                color = dim,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 12.sp,
                                modifier = Modifier.fillMaxWidth().padding(12.dp),
                                textAlign = TextAlign.Center
                            )
                        }
                    } else {
                        items(filteredEntries.size, key = { filteredEntries[it].key }) { idx ->
                            val entry = filteredEntries[idx]
                            GenrePickerRow(
                                label = entry.label,
                                selected = entry.selected || idx == safeHighlight,
                                opensSubmenu = false,
                                fg = if (idx == safeHighlight && !entry.selected) accent else fg,
                                bg = bg,
                                dim = dim,
                                onClick = entry.onSelect
                            )
                        }
                    }
                } else when (state.activeTab) {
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
                        GenrePickerRow(
                            label = genre.label,
                            selected = selected,
                            opensSubmenu = false,
                            fg = fg,
                            bg = bg,
                            dim = dim
                        ) {
                            viewModel.selectFmGenre(genre)
                            onDismiss()
                        }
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
                    SfxSynth.TAB -> items(SfxGenre.entries, key = { it.name }) { genre ->
                        val selected = genre == state.selectedSfxGenre
                        val itemColor = if (isPrism) prismColors.prismAt(5) else accent
                        Text(
                            text = "${if (selected) "(*)" else "( )"} ${genre.label.uppercase()}",
                            color = if (selected) bg else itemColor,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 13.sp,
                            modifier = Modifier.fillMaxWidth().background(if (selected) itemColor else bg).border(1.dp, dim)
                                .clickable { viewModel.selectSfxGenre(genre); onDismiss() }.padding(8.dp)
                        )
                    }
                    ArcadeSynth.TAB -> items(ArcadeGenre.entries, key = { it.name }) { genre ->
                        val selected = genre == state.selectedArcadeGenre
                        val itemColor = if (isPrism) prismColors.prismAt(3) else accent
                        Text(
                            text = "${if (selected) "(*)" else "( )"} ${genre.label.uppercase()}",
                            color = if (selected) bg else itemColor,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 13.sp,
                            modifier = Modifier.fillMaxWidth().background(if (selected) itemColor else bg).border(1.dp, dim)
                                .clickable { viewModel.selectArcadeGenre(genre); onDismiss() }.padding(8.dp)
                        )
                    }
                    GlitchSynth.TAB -> items(GlitchGenre.entries, key = { it.name }) { genre ->
                        val selected = genre == state.selectedGlitchGenre
                        val itemColor = if (isPrism) prismColors.prismAt(2) else accent
                        Text(
                            text = "${if (selected) "(*)" else "( )"} ${genre.label.uppercase()}",
                            color = if (selected) bg else itemColor,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 13.sp,
                            modifier = Modifier.fillMaxWidth().background(if (selected) itemColor else bg).border(1.dp, dim)
                                .clickable { viewModel.selectGlitchGenre(genre); onDismiss() }.padding(8.dp)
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

