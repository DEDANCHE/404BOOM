package com.dedanche.sp404companion

import android.app.Activity
import android.os.Bundle
import android.util.Log
import android.widget.TextView
import com.dedanche.sp404companion.core.audio.*
import com.dedanche.sp404companion.baseline.Sub808KitGenerator as OldGenerator
import com.dedanche.sp404companion.baseline.Sub808Synth as OldSynth
import com.dedanche.sp404companion.baseline.Sub808Patch as OldPatch
import com.dedanche.sp404companion.baseline.Sub808Genre as OldGenre
import kotlin.random.Random

/** Repeatable device benchmark against the frozen renderer; never included in release builds. */
class AudioBenchmarkActivity : Activity() {
    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        val status = TextView(this).apply { text = "Checking audio generation…"; textSize = 20f; setPadding(32, 80, 32, 32) }
        setContentView(status)
        Thread({
            try {
                repeat(1) { OldSynth.render(OldPatch(decayMs = 150f)); Sub808Synth.render(Sub808Patch(decayMs = 150f)) }
                val names = listOf("ELECTRO_808")
                for (name in names) {
                    runOnUiThread { status.text = "Checking 808 generation…" }
                    Log.i("404BOOM_BENCH", "START $name")
                    val oldTimes = ArrayList<Long>()
                    val newTimes = ArrayList<Long>()
                    repeat(1) { pass ->
                        fun old() {
                            val start = System.nanoTime()
                            val kit = OldGenerator.generateRandom808Kit(OldGenre.valueOf(name), random = Random(404))
                            kit.forEach { AudioDecoder.matchHeadroom(it.pcm, -13.5f) }
                            oldTimes += (System.nanoTime() - start) / 1_000_000
                        }
                        fun newer() {
                            val start = System.nanoTime()
                            val kit = Sub808KitGenerator.generateRandom808Kit(Sub808Genre.valueOf(name), random = Random(404), activePadIndices = emptySet())
                            KitShaper.shapeKit(kit, KitDynamicsMode.HARD_127, TailLimitMode.FULL, 404)
                            newTimes += (System.nanoTime() - start) / 1_000_000
                        }
                        if (pass % 2 == 0) { old(); newer() } else { newer(); old() }
                    }
                    Log.i("404BOOM_BENCH", "$name originalMs=${oldTimes.sorted()[0]} upgradedMs=${newTimes.sorted()[0]}")
                }
                val originalCases: List<Pair<String, () -> List<com.dedanche.sp404companion.baseline.KitPad>>> = listOf(
                    "VA" to { com.dedanche.sp404companion.baseline.KitGenerator.generateRandomKit(com.dedanche.sp404companion.baseline.KitFlavor.TRAP_DRILL, random = Random(404), activePadIndices = setOf(0, 2, 4, 11)) },
                    "FM" to { com.dedanche.sp404companion.baseline.FmDrumSynth.generateRandomFmKit(com.dedanche.sp404companion.baseline.FmDrumGenre.DIGITONE_CLUB, random = Random(404), activePadIndices = setOf(0, 2, 4, 11)) },
                    "MDL" to { com.dedanche.sp404companion.baseline.ModalDrumSynth.generateRandomModalKit(com.dedanche.sp404companion.baseline.ModalDrumGenre.AMAPIANO_LOG, random = Random(404), activePadIndices = setOf(0, 2, 4, 11)) },
                    "CHP" to { com.dedanche.sp404companion.baseline.ChipDrumSynth.generateRandomChipKit(com.dedanche.sp404companion.baseline.ChipDrumGenre.GAMEBOY_DMG, random = Random(404), activePadIndices = setOf(0, 2, 4, 11)) },
                    "GRN" to { com.dedanche.sp404companion.baseline.PdGrainDrumSynth.generateRandomPdGrainKit(com.dedanche.sp404companion.baseline.PdGrainGenre.CASIO_CZ_CLASSIC, random = Random(404), activePadIndices = setOf(0, 2, 4, 11)) }
                )
                val upgradedCases: List<() -> List<KitPad>> = listOf(
                    { KitGenerator.generateRandomKit(KitFlavor.TRAP_DRILL, random = Random(404), activePadIndices = emptySet()) },
                    { FmDrumSynth.generateRandomFmKit(FmDrumGenre.DIGITONE_CLUB, random = Random(404), activePadIndices = emptySet()) },
                    { ModalDrumSynth.generateRandomModalKit(ModalDrumGenre.AMAPIANO_LOG, random = Random(404), activePadIndices = emptySet()) },
                    { ChipDrumSynth.generateRandomChipKit(ChipDrumGenre.GAMEBOY_DMG, random = Random(404), activePadIndices = emptySet()) },
                    { PdGrainDrumSynth.generateRandomPdGrainKit(PdGrainGenre.CASIO_CZ_CLASSIC, random = Random(404), activePadIndices = emptySet()) }
                )
                originalCases.forEachIndexed { i, (name, original) ->
                    runOnUiThread { status.text = "Checking $name generation…" }
                    Log.i("404BOOM_BENCH", "START $name")
                    val before = ArrayList<Long>(); val after = ArrayList<Long>()
                    repeat(1) { pass ->
                        fun old() { val start = System.nanoTime(); com.dedanche.sp404companion.baseline.KitShaper.shapeKit(original(), com.dedanche.sp404companion.baseline.KitDynamicsMode.HARD_127, com.dedanche.sp404companion.baseline.TailLimitMode.FULL, 404, activePadIndices = setOf(0, 2, 4, 11)); before += (System.nanoTime()-start)/1_000_000 }
                        fun newer() { val start = System.nanoTime(); KitShaper.shapeKit(upgradedCases[i](), KitDynamicsMode.HARD_127, TailLimitMode.FULL, 404, activePadIndices = setOf(0, 2, 4, 11)); after += (System.nanoTime()-start)/1_000_000 }
                        if (pass % 2 == 0) { old(); newer() } else { newer(); old() }
                    }
                    Log.i("404BOOM_BENCH", "$name originalMs=${before.sorted()[0]} upgradedMs=${after.sorted()[0]}")
                }
                Log.i("404BOOM_BENCH", "DONE")
            } catch (t: Throwable) { Log.e("404BOOM_BENCH", "FAILED", t) }
            finally { runOnUiThread { finish() } }
        }, "808 comparison").start()
    }
}
