package com.dedanche.sp404companion.ui.viewmodel

import java.util.Locale
import kotlin.random.Random

internal data class GenerationRoll<G>(
    val seedInt: Int,
    val seedHex: String,
    val random: Random,
    val resolvedGenre: G
)

internal object GenerationCoordinator {
    private const val GENRE_SALT = 0x404B00

    fun nextSeed(): Int = Random.nextInt(0x1000, 0x10000)

    fun <G> prepare(
        selected: G,
        resolve: (G, Random) -> G,
        seedInt: Int = nextSeed()
    ): GenerationRoll<G> = GenerationRoll(
        seedInt = seedInt,
        seedHex = "%04X".format(Locale.ROOT, seedInt),
        random = Random(seedInt),
        resolvedGenre = resolve(selected, Random(seedInt xor GENRE_SALT))
    )
}
