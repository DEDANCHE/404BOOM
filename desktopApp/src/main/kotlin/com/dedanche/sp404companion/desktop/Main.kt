package com.dedanche.sp404companion.desktop

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import com.dedanche.sp404companion.core.audio.KitDynamicsMode
import com.dedanche.sp404companion.core.audio.KitFlavor
import com.dedanche.sp404companion.core.audio.KitGenerator
import com.dedanche.sp404companion.core.audio.KitPad
import com.dedanche.sp404companion.core.audio.KitShaper
import com.dedanche.sp404companion.core.audio.TailLimitMode
import com.dedanche.sp404companion.core.usb.Sp404LocalZipBuilder
import com.dedanche.sp404companion.core.usb.WavBitFormat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.awt.FileDialog
import java.awt.Frame
import java.io.File
import kotlin.random.Random

fun main() = application {
    val windowState = rememberWindowState(width = 1120.dp, height = 760.dp)
    Window(
        onCloseRequest = ::exitApplication,
        state = windowState,
        title = "404BOOM — SP-404MK2 Companion (Desktop)"
    ) {
        DesktopAppRoot()
    }
}

@Composable
private fun DesktopAppRoot() {
    val scope = rememberCoroutineScope()
    val audio = remember { JvmTrXsAudioBackend() }
    val midi = remember { JvmMidiService() }
    val paths = remember { DesktopPaths.create() }
    DisposableEffect(Unit) {
        onDispose { audio.release() }
    }

    val bg = Color(0xFF0A0A0A)
    val fg = Color(0xFF00FF66)
    val dim = Color(0xFF1F6638)
    val accent = Color(0xFFFFB000)

    var selectedGenre by remember { mutableStateOf(KitFlavor.BOOM_BAP) }
    var selectedPad by remember { mutableIntStateOf(0) }
    var seed by remember { mutableIntStateOf(404) }
    var pads by remember {
        mutableStateOf(
            KitShaper.shapeKit(
                KitGenerator.generateRandomKit(KitFlavor.BOOM_BAP, random = Random(404)),
                KitDynamicsMode.HARD_127,
                TailLimitMode.FULL,
                404
            )
        )
    }
    var status by remember { mutableStateOf("READY · DESKTOP JVM · MIDI OUTS: ${midi.listOutputPorts().size}") }

    fun reroll(genre: KitFlavor = selectedGenre) {
        selectedGenre = genre
        val nextSeed = Random.nextInt(1, 999_999)
        seed = nextSeed
        status = "GENERATING ${genre.shortLabel} #$nextSeed..."
        scope.launch {
            val generated = withContext(Dispatchers.Default) {
                val raw = KitGenerator.generateRandomKit(genre, random = Random(nextSeed))
                KitShaper.shapeKit(raw, KitDynamicsMode.HARD_127, TailLimitMode.FULL, nextSeed)
            }
            pads = generated
            status = "KIT READY: ${genre.shortLabel} #$nextSeed"
        }
    }

    fun triggerPad(idx: Int) {
        val pad = pads.getOrNull(idx) ?: return
        selectedPad = idx
        if (pad.pcm.isNotEmpty()) {
            val (pcm, ch) = pad.resolvedPcm(stereo = true)
            audio.play(pcm, sampleRate = 48000, channels = ch)
            status = "PAD ${idx + 1}: ${pad.name}"
        }
    }

    fun exportZip() {
        val dialog = FileDialog(null as Frame?, "Export SP-404MK2 Kit ZIP", FileDialog.SAVE).apply {
            directory = paths.filesDir.absolutePath
            file = "404BOOM_${selectedGenre.shortLabel}_$seed.zip"
            isVisible = true
        }
        val dir = dialog.directory ?: return
        val name = dialog.file ?: return
        val outFile = File(dir, if (name.endsWith(".zip", ignoreCase = true)) name else "$name.zip")
        scope.launch {
            status = "EXPORTING ${outFile.name}..."
            runCatching {
                withContext(Dispatchers.IO) {
                    FileDocumentSink(outFile).openOutputStream()?.use { stream ->
                        Sp404LocalZipBuilder.exportLocalZip(
                            outputStream = stream,
                            bankChar = 'A',
                            genreTag = selectedGenre.shortLabel,
                            suggestedBpm = 92,
                            pads = pads,
                            formats = setOf(WavBitFormat.PCM_16BIT),
                            exportStereo = true,
                            reserveExportSequenceStart = { 1L }
                        )
                    }
                }
            }.onSuccess {
                status = "EXPORTED: ${outFile.absolutePath}"
            }.onFailure { err ->
                status = "EXPORT ERR: ${err.message}"
            }
        }
    }

    val pressed = remember { mutableSetOf<Key>() }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(bg)
            .padding(12.dp)
            .focusable()
            .onPreviewKeyEvent { ev ->
                val idx = desktopPadIndexForKey(ev.key) ?: return@onPreviewKeyEvent false
                if (ev.type == KeyEventType.KeyUp) {
                    pressed.remove(ev.key)
                    return@onPreviewKeyEvent false
                }
                if (ev.type == KeyEventType.KeyDown && pressed.add(ev.key)) {
                    triggerPad(idx)
                    return@onPreviewKeyEvent true
                }
                false
            },
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().border(1.dp, fg).padding(8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "404BOOM DESKTOP // ${selectedGenre.shortLabel} #$seed",
                color = fg,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp
            )
            Text(
                status,
                color = accent,
                fontFamily = FontFamily.Monospace,
                fontSize = 12.sp
            )
        }

        Row(modifier = Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            // Left: 4x4 Pad Matrix
            Column(
                modifier = Modifier.weight(0.62f).fillMaxHeight(),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                for (row in 0 until 4) {
                    Row(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        for (col in 0 until 4) {
                            val idx = row * 4 + col
                            val pad: KitPad? = pads.getOrNull(idx)
                            val isSel = idx == selectedPad
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .border(BorderStroke(if (isSel) 2.dp else 1.dp, if (isSel) accent else fg))
                                    .clickable { triggerPad(idx) }
                                    .padding(8.dp)
                            ) {
                                Text(
                                    text = "[%02d] %s".format(idx + 1, pad?.name ?: "EMPTY"),
                                    color = if (isSel) accent else fg,
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }

            // Right: Controls & Genre Switcher
            Column(
                modifier = Modifier.weight(0.38f).fillMaxHeight().border(1.dp, dim).padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("CONTROLS (KEYS: 1234 / QWER / ASDF / ZXCV)", color = accent, fontFamily = FontFamily.Monospace, fontSize = 11.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DesktopActionButton("[RANDOM KIT]", fg, bg) { reroll() }
                    DesktopActionButton("[EXPORT ZIP]", accent, bg) { exportZip() }
                    DesktopActionButton("[STOP AUDIO]", fg, bg) { audio.stop() }
                }
                Spacer(Modifier.height(4.dp))
                Text("VA GENRES", color = fg, fontFamily = FontFamily.Monospace, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                KitFlavor.entries.filter { it != KitFlavor.RANDOM }.take(10).chunked(2).forEach { pair ->
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        pair.forEach { g ->
                            val active = g == selectedGenre
                            DesktopActionButton(
                                label = g.shortLabel,
                                color = if (active) accent else fg,
                                bg = bg,
                                modifier = Modifier.weight(1f)
                            ) { reroll(g) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DesktopActionButton(
    label: String,
    color: Color,
    bg: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .border(1.dp, color)
            .background(bg)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(label, color = color, fontFamily = FontFamily.Monospace, fontSize = 12.sp, fontWeight = FontWeight.Bold)
    }
}

private fun desktopPadIndexForKey(key: Key): Int? = when (key) {
    Key.One -> 0; Key.Two -> 1; Key.Three -> 2; Key.Four -> 3
    Key.Q -> 4; Key.W -> 5; Key.E -> 6; Key.R -> 7
    Key.A -> 8; Key.S -> 9; Key.D -> 10; Key.F -> 11
    Key.Z -> 12; Key.X -> 13; Key.C -> 14; Key.V -> 15
    else -> null
}
