package com.dedanche.sp404companion.ui.viewmodel

import java.util.Locale
import kotlin.random.Random

data class GenerationRoll<G>(
    val seedInt: Int,
    val seedHex: String,
    val random: Random,
    val resolvedGenre: G
)

data class GenerationSeed(
    val seedInt: Int,
    val seedHex: String,
    val random: Random
)

object GenerationCoordinator {
    private const val GENRE_SALT = 0x404B00

    fun nextSeed(): Int = Random.nextInt(0x1000, 0x10000)

    fun prepareSeed(seedInt: Int = nextSeed()): GenerationSeed = GenerationSeed(
        seedInt = seedInt,
        seedHex = "%04X".format(Locale.ROOT, seedInt),
        random = Random(seedInt)
    )

    // Only live wildcard rolls avoid the last genre. Manual replay and initial
    // generation are history independent, and register draws start at the stored seed.
    fun <G> prepareLive(
        selected: G, resolve: (G, Random) -> G, previous: G, initial: Boolean,
        explicitSeed: Int?, previousSeed: String? = null
    ): GenerationRoll<G> {
        var roll = prepare(selected, resolve, explicitSeed ?: nextSeed())
        if (initial || explicitSeed != null) return roll
        repeat(64) {
            if (roll.seedHex != previousSeed &&
                (roll.resolvedGenre == selected || roll.resolvedGenre != previous)) return roll
            roll = prepare(selected, resolve, (roll.seedInt + 1) and 0xffff)
        }
        // A resolver with only one available style must still be able to finish.
        return roll
    }

    fun <G> prepare(
        selected: G,
        resolve: (G, Random) -> G,
        seedInt: Int = nextSeed()
    ): GenerationRoll<G> {
        val seed = prepareSeed(seedInt)
        return GenerationRoll(
            seedInt = seed.seedInt,
            seedHex = seed.seedHex,
            random = seed.random,
            resolvedGenre = resolve(selected, Random(seed.seedInt xor GENRE_SALT))
        )
    }
}
