package com.dedanche.sp404companion.core.audio

/** Original practice loops inspired by Caribbean styles, not traditional transcriptions.
 * Literal pad slots shared by CAR6 kits; avoid slots 14/15 whose MDL roles differ.
 */
internal object CaribbeanGrooves {
    private val rhythms = mapOf(
        "LEWOZ" to listOf("0:0,6,10", "4:4,12", "1:3,8,14", "9:5,11", "12:0,2,4,6,8,10,12,14"),
        "TOUMBLACK" to listOf("0:0,7,10", "4:3,8,13", "1:4,12", "10:2,6,15", "12:0,2,4,6,8,10,12,14"),
        "KALADJA" to listOf("0:0,8", "4:4,12", "1:6,14", "9:3,11", "13:2,6,10,14"),
        "GRAJ" to listOf("0:0,5,8,13", "4:3,11", "2:6,14", "9:4,12", "12:0,2,4,6,8,10,12,14"),
        "WOULE" to listOf("0:0,6,12", "4:3,9,15", "1:4,10", "10:7,13", "13:2,5,8,11,14"),
        "MENDE" to listOf("0:0,4,8,12", "4:2,6,10,14", "2:3,7,11,15", "9:5,13", "12:0,2,4,6,8,10,12,14"),
        "PADJANBEL" to listOf("0:0,6,11", "4:3,8,14", "1:4,12", "10:7,15", "13:2,5,10,13"),
        "BELE_DOU" to listOf("0:0,8", "1:4,12", "4:6,14", "6:3,11", "8:0,4,8,12", "9:2,6,10,14"),
        "BELE_DOU_VAR" to listOf("0:0,8", "1:4,12", "4:6,14", "6:3,10,15", "8:0,4,8,12", "9:2,6,10,14"),
        "LEWOZ_VAR" to listOf("0:0,6,10", "4:4,12", "1:3,8,14", "9:5,11", "6:7,13,15", "12:0,2,4,6,8,10,12,14"),
        "BELE_PIK" to listOf("0:0,6,10", "2:4,12", "5:7,15", "6:3,11", "8:0,4,8,12", "9:2,6,10,14")
    )
    fun pattern(id: String): GroovePattern {
        val steps = List(16) { mutableListOf<Int>() }
        for (row in rhythms.getValue(id)) {
            val (pad, hits) = row.split(':')
            for (hit in hits.split(',')) steps[hit.toInt()].add(pad.toInt())
        }
        return GroovePattern("CAR7 ~ $id", 50, steps.map { it.distinct().sorted() })
    }
    data class Hit(val tick: Int, val pad: Int, val velocity: Int)

    // Shared performance layer; one hit per pad and quantized step.
    fun performance(pattern: GroovePattern): List<Hit> {
        val ternary = subdivisions(pattern) == 12
        return pattern.steps.take(16).flatMapIndexed { step, pads ->
            pads.filter { it in 0..15 }.distinct().map { pad ->
                val base = if (ternary) ((step * 12 + 8) / 16).coerceAtMost(11) * 160 else step * 120
                val offset = if (step == 0) 0 else ((step * 7 + pad * 3) % 13) - 6
                val velocity = (if (pattern.name.startsWith("SHATTA")) { if (pad == 0) 119 else if (pad in 4..7 || pad == 13) 84 else 105 } else if (pad == 0) 116 else if (pad in 9..13) 78 else 99) +
                    (if (step % 4 == 0) 8 else 0) - (step * 3 + pad) % 12
                Hit((base + offset).coerceIn(0, 1859), pad, velocity.coerceIn(1, 127))
            }
        }.sortedBy { it.tick }.distinctBy { ((it.tick * subdivisions(pattern) + 960) / 1920).coerceIn(0, subdivisions(pattern) - 1) to it.pad }
    }
    fun subdivisions(pattern: GroovePattern): Int =
        if (pattern.name in setOf("CAR7 ~ WOULE", "CAR7 ~ PADJANBEL", "CAR7 ~ BELE_PIK")) 12 else 16

    fun previewVelocities(pattern: GroovePattern): IntArray {
        val count = subdivisions(pattern)
        val result = IntArray(count * 16) { 127 }
        if (!isCaribbean(pattern)) return result
        val hits = performance(pattern)
        for (hit in hits) {
            val step = ((hit.tick * count + 960) / 1920).coerceIn(0, count - 1)
            result[step * 16 + hit.pad] = hit.velocity
        }
        return result
    }
    fun previewDelays(pattern: GroovePattern): IntArray {
        val count = subdivisions(pattern)
        val result = IntArray(count * 16)
        if (!isCaribbean(pattern)) return result
        for (hit in performance(pattern)) {
            val step = ((hit.tick * count + 960) / 1920).coerceIn(0, count - 1)
            // Native scheduling is causal: shift signed offsets by six ticks.
            result[step * 16 + hit.pad] = if (step == 0) hit.tick else (hit.tick - step * (1920 / count) + 6).coerceIn(0, 12)
        }
        return result
    }
    fun previewMasks(pattern: GroovePattern): IntArray {
        val count = subdivisions(pattern)
        val masks = IntArray(count)
        pattern.steps.take(16).forEachIndexed { step, pads ->
            val index = ((step * count + 8) / 16).coerceAtMost(count - 1)
            for (pad in pads) if (pad in 0..15) masks[index] = masks[index] or (1 shl pad)
        }
        return masks
    }
    fun isCaribbean(pattern: GroovePattern) = pattern.name.startsWith("CAR7 ~ ") || pattern.name == "SHATTA" || pattern.name == "SHATTA BASS" || pattern.name == "SHATTA VAR"
}
