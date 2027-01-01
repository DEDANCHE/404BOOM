package com.dedanche.sp404companion.desktop

import com.dedanche.sp404companion.core.audio.*
import com.dedanche.sp404companion.core.usb.Sp404LocalZipBuilder
import com.dedanche.sp404companion.ui.viewmodel.SlicerExport
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.zip.ZipInputStream
import org.junit.Assert.*
import org.junit.Test
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.dedanche.sp404companion.ui.screens.SlicerInspectorFrame
import com.dedanche.sp404companion.ui.screens.SlicerPadGrid
import com.dedanche.sp404companion.ui.viewmodel.EngineTab

class SlicerTest {
    @Test fun slicerDoesNotShadowAnyGenerator() {
        assertNull(EngineTab.fromTabId(EngineTab.SLICER_TAB_ID))
        assertTrue(EngineTab.SLICER_TAB_ID <= EngineTab.MAX_TAB_ID)
    }

    @OptIn(ExperimentalComposeUiApi::class)
    @Test fun allSixteenPadsAreSquareInPortraitAndLandscape() {
        for ((w, h) in listOf(1080 to 1200, 960 to 365, 351 to 400, 1440 to 499)) {
            for (scale in listOf(1f, 1.25f, 2.75f)) {
                val sizes = mutableMapOf<Int, IntSize>()
                val scene = ImageComposeScene(width = w, height = h, density = Density(scale)) {
                    SlicerPadGrid(Modifier.fillMaxSize()) { i, cell ->
                        Box(cell.onGloballyPositioned { sizes[i] = it.size })
                    }
                }
                try {
                    scene.render().close()
                    assertEquals(16, sizes.size)
                    assertEquals(1, sizes.values.distinct().size)
                    assertTrue(sizes.values.all { it.width == it.height && it.width > 0 })
                } finally {
                    scene.close()
                }
            }
        }
    }

    @OptIn(ExperimentalComposeUiApi::class)
    @Test fun inspectorFooterStaysPinnedAndVisibleAcrossDesktopSizes() {
        for ((w, h) in listOf(400 to 800, 460 to 1020)) {
            var headerRect: Rect? = null
            var footerRect: Rect? = null
            val scene = ImageComposeScene(width = w, height = h, density = Density(1f)) {
                SlicerInspectorFrame(
                    modifier = Modifier.fillMaxSize(),
                    pinChrome = true,
                    scrollableWhenUnpinned = true,
                    fg = Color(0xFFE6EAEE),
                    bg = Color(0xFF141619),
                    accent = Color(0xFF2BC4D8),
                    tr = null,
                    shape = RoundedCornerShape(6.dp),
                    header = {
                        Box(Modifier.fillMaxWidth().height(80.dp).onGloballyPositioned { headerRect = it.boundsInRoot() })
                    },
                    body = {
                        repeat(30) { Box(Modifier.fillMaxWidth().height(40.dp)) }
                    },
                    footer = {
                        Box(Modifier.fillMaxWidth().height(72.dp).onGloballyPositioned { footerRect = it.boundsInRoot() })
                    }
                )
            }
            try {
                scene.render().close()
                val hr = requireNotNull(headerRect) { "Header not placed at ${w}x${h}" }
                val fr = requireNotNull(footerRect) { "Footer not placed at ${w}x${h}" }
                assertTrue("Header should stay near top ($hr)", hr.top <= 20f)
                assertTrue("Footer should stay fully visible within $h px ($fr)", fr.bottom <= h + 1f)
                assertTrue("Footer must stay below header ($hr vs $fr)", fr.top > hr.bottom)
            } finally {
                scene.close()
            }
        }
    }

    private val source = DecodedAudio(ShortArray(9600) { ((it % 77 - 38) * 500).toShort() },
        2, 48000, 4800, 100, floatArrayOf())

    @Test fun slicerZipOnlyContains16Bit48kHzWavsAndSkipsEmptySlots() {
        val pads = SampleSlicer.sliceIntoPads(source, "kit", markers = listOf(0, 2400, 4800)) +
            (2..15).map { KitPad(it, "---", ShortArray(0)) }
        val output = ByteArrayOutputStream()
        val export = SlicerExport('C', true)
        Sp404LocalZipBuilder.exportLocalZip(output, export.bank, "SLICER", 120, pads,
            export.zipFormats, "SLICER", export.stereo, null) { 1L }
        var count = 0
        ZipInputStream(output.toByteArray().inputStream()).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                if (!entry.name.endsWith(".wav", ignoreCase = true)) continue
                val wav = ByteBuffer.wrap(zip.readBytes()).order(ByteOrder.LITTLE_ENDIAN)
                assertEquals(16, wav.getShort(34).toInt())
                assertEquals(48000, wav.getInt(24))
                assertEquals(2, wav.getShort(22).toInt())
                assertEquals(2400 * 4, wav.getInt(40))
                count++
            }
        }
        assertEquals(2, count)
    }

    @Test fun reverseRetainsStereoPairsAndOnlyChangesRequestedPad() {
        val original = source.pcmData.clone()
        val reordered = ShortArray(4800) { i -> original[(4799 - i / 2) * 2 + i % 2] }
        for (high in listOf(false, true)) {
            fun input(pcm: ShortArray) = source.copy(pcmData = pcm, totalFrames = pcm.size / 2,
                pcmFloat = if (high) FloatArray(pcm.size) { pcm[it] / 32768f } else null)
            val bounds = listOf(0, 2400, 4800)
            val forward = SampleSlicer.sliceIntoPads(input(original), "kit", markers = bounds)
            val bank = SampleSlicer.sliceIntoPads(input(source.pcmData), "kit", markers = bounds, reversedPads = setOf(1))
            val expected = SampleSlicer.sliceIntoPads(input(reordered), "ref", markers = listOf(0, 2400)).single()
            assertArrayEquals(forward[0].stereoPcm, bank[0].stereoPcm)
            assertArrayEquals(expected.stereoPcm, bank[1].stereoPcm)
            assertFalse(forward[1].stereoPcm!!.contentEquals(bank[1].stereoPcm!!))
            assertArrayEquals(original, source.pcmData)
        }
    }

    @Test fun customTrimAndCueRenderIdenticallyWithoutChangingSource() {
        val original = source.pcmData.clone()
        val bank = SampleSlicer.sliceIntoPads(source, "kit", markers = listOf(128, 2000, 4700), chokeGroup = 4)
        val cue = SampleSlicer.sliceIntoPads(source, "cue", markers = listOf(2000, 4700)).single()
        assertEquals(listOf(1872, 2700), bank.map { it.pcm.size })
        assertEquals(4, bank[1].muteGroup)
        assertEquals(5400, cue.stereoPcm!!.size)
        assertTrue(cue.stereoPcm!!.any { it.toInt() != 0 })
        assertArrayEquals(cue.stereoPcm, bank[1].stereoPcm)
        assertArrayEquals(original, source.pcmData)
    }

    @Test fun rejectUnorderedOutOfBoundsAndOverfullBanks() {
        for (marks in listOf(listOf(0, 63), listOf(600, 300), listOf(-1, 200), listOf(0, 4801),
                (0..17).map { it * 100 }, emptyList())) {
            assertThrows(IllegalArgumentException::class.java) {
                SampleSlicer.sliceIntoPads(source, "kit", markers = marks)
            }
        }
    }

    @Test fun gridMatchesLegacyRendererForSixteenPads() {
        val spans = SampleSlicer.detectBoundaries(source, ChopMode.EQUAL_16)
        val manual = SampleSlicer.sliceIntoPads(source, "kit", markers = spans.map { it.first } + spans.last().second)
        val legacy = SampleSlicer.sliceIntoPads(source, "kit", ChopMode.EQUAL_16)
        assertEquals(16, manual.size)
        manual.forEachIndexed { index, pad -> assertArrayEquals(legacy[index].pcm, pad.pcm) }
    }

    @Test fun planRespectsOrderReverseAndChokeGroup() {
        val bounds = listOf(0, 1600, 3200, 4800)
        val order = listOf(2, 0, 1)
        val plan = SampleSlicer.Plan(
            source, "plan", bounds,
            reversed = setOf(2), order = order, color = MasterColorMode.CLEAN,
            group = 5, pitch = 0f
        )
        val direct = SampleSlicer.sliceIntoPads(
            source, "plan", markers = bounds, reversedPads = setOf(2),
            chokeGroup = 5, order = order
        )
        assertEquals(3, plan.count)
        for (slot in 0 until plan.count) {
            val rendered = plan.render(slot) {}
            assertEquals(slot, rendered.padIndex)
            assertEquals(5, rendered.muteGroup)
            assertArrayEquals(direct[slot].stereoPcm, rendered.stereoPcm)
        }
    }
}
