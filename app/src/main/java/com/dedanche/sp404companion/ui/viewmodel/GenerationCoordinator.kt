package com.dedanche.sp404companion.ui.viewmodel

import java.util.Locale
import kotlin.random.Random

internal data class GenerationRoll<G>(
    val seedInt: Int,
    val seedHex: String,
    val random: Random,
    val resolvedGenre: G
)

internal data class GenerationSeed(
    val seedInt: Int,
    val seedHex: String,
    val random: Random
)

internal object GenerationCoordinator {
    private const val GENRE_SALT = 0x404B00

    fun nextSeed(): Int = Random.nextInt(0x1000, 0x10000)

    fun prepareSeed(seedInt: Int = nextSeed()): GenerationSeed = GenerationSeed(
        seedInt = seedInt,
        seedHex = "%04X".format(Locale.ROOT, seedInt),
        random = Random(seedInt)
    )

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
