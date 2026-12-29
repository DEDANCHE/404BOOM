import com.dedanche.sp404companion.core.audio.*
import kotlin.random.Random

// Standalone JVM probe. Measurements cover the raw generators before kit processing.
fun main(args: Array<String>) {
    System.setOut(java.io.PrintStream(System.out, true, Charsets.UTF_8))
    val first = args.firstOrNull()?.toInt() ?: 404
    val runs = args.getOrNull(1)?.toInt() ?: 1
    require(runs in 1..100)
    println("engine,genre,pad,voice,t95_ms,attack10_pct,peak,kit_ms,rail_samples,edge,hash,seed,first_pcm,last_pcm")
    repeat(runs) { pass -> measureBanks(first + pass) }
}

private fun measureBanks(seed: Int) {
    fun measure(engine: String, genre: String, render: (Random) -> List<KitPad>) {
        val start = System.nanoTime()
        val pads = render(Random(seed))
        val ms = (System.nanoTime() - start) / 1000000
        for (pad in pads) {
            val x = pad.pcm
            var energy = 0.0
            var attack = 0.0
            var peak = 0
            for (i in x.indices) {
                val value = x[i].toDouble()
                energy += value * value
                if (i < 480) attack += value * value
                peak = maxOf(peak, kotlin.math.abs(x[i].toInt()))
            }
            var sum = 0.0
            var end = 0
            while (end < x.size && sum < energy * .95) {
                val v = x[end++].toDouble()
                sum += v * v
            }
            val role = pad.voice?.name ?: pad.malletPatch?.instrument?.name ?: pad.name.replace(',', ' ')
            val rails = x.count { kotlin.math.abs(it.toInt()) >= 32767 }
            val edge = if (x.isEmpty()) 0 else maxOf(kotlin.math.abs(x.first().toInt()), kotlin.math.abs(x.last().toInt()))
            println("$engine,$genre,${pad.padIndex+1},$role,${end/48.0},${attack*100/energy.coerceAtLeast(1.0)},$peak,$ms,$rails,$edge,${x.contentHashCode()},$seed,${x.firstOrNull() ?: 0},${x.lastOrNull() ?: 0}")
        }
    }
    for (g in KitFlavor.entries.filter { it.rhythmModel != VaRhythmModel.VA })
        measure("VA", g.name) { KitGenerator.generateRandomKit(g, random = it) }
    for (g in HybridDrumGenre.entries.filter { it != HybridDrumGenre.ANY })
        measure("HYB", g.name) { HybridDrumSynth.generateRandomHybridKit(g, 36, MusicalScale.NATURAL_MINOR, it, (0..15).toSet()) }
    for (g in FmDrumGenre.entries.filter { it != FmDrumGenre.ANY })
        measure("FM", g.name) { FmDrumSynth.generateRandomFmKit(g, random = it) }
    for (g in AdditiveDrumGenre.entries.filter { it != AdditiveDrumGenre.ANY })
        measure("ADD", g.name) { AdditiveDrumSynth.generateRandomAdditiveKit(g, random = it) }
    for (g in HandPercGenre.entries.filter { it != HandPercGenre.ANY })
        measure("LAT", g.name) { HandPercSynth.generateRandomPercKit(g, random = it) }
    for (g in MembraneDrumGenre.entries.filter { it != MembraneDrumGenre.ANY })
        measure("PRC", g.name) { MembraneDrumSynth.generateRandomMembraneKit(g, random = it) }
    for (g in AfricanPercGenre.entries.filter { it != AfricanPercGenre.ANY })
        measure("AFR", g.name) { AfricanPercSynth.generateRandomAfricanPercKit(g, random = it) }
    for (g in AsianPercGenre.entries.filter { it != AsianPercGenre.ANY })
        measure("ASI", g.name) { AsianPercSynth.generateRandomAsianPercKit(g, random = it) }
    for (g in MalletGenre.entries.filter { it != MalletGenre.ANY })
        measure("MLT", g.name) { MalletBarSynth.generateRandomMalletKit(g, random = it) }
    for (g in Sub808Genre.entries.filter { it != Sub808Genre.ANY })
        measure("808", g.name) { Sub808KitGenerator.generateRandom808Kit(g, random = it) }
    for (g in ChipDrumGenre.entries.filter { it != ChipDrumGenre.ANY })
        measure("CHP", g.name) { ChipDrumSynth.generateRandomChipKit(g, random = it) }
    for (g in VintageDrumGenre.entries.filter { it.machineGroup != null })
        measure("OLD", g.name) { VintageDrumSynth.generateRandomKit(g, it).second }
}
