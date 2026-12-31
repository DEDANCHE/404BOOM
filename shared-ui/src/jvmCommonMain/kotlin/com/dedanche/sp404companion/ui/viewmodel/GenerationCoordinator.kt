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
        explicitSeed: Int?, previousSeed: String? = null,
        recent: List<Pair<String, G>> = emptyList(),
        similar: ((G, G) -> Boolean)? = null
    ): GenerationRoll<G> {
        var roll = prepare(selected, resolve, explicitSeed ?: nextSeed())
        if (initial || explicitSeed != null) return roll
        var fallback: GenerationRoll<G>? = null
        var bestPenalty = Int.MAX_VALUE
        repeat(64) {
            val genre = roll.resolvedGenre
            val usedSeed = roll.seedHex == previousSeed || recent.any { it.first == roll.seedHex }
            if (!usedSeed) {
                if (genre == selected) return roll
                val last = recent.indexOfLast { it.second == genre }
                val related = if (similar == null) -1 else recent.indexOfLast { similar(genre, it.second) }
                val penalty = when {
                    genre == previous -> 100
                    similar?.invoke(genre, previous) == true -> 20 + last + 1
                    last >= 0 -> 10 + last
                    related >= 0 -> related + 1
                    else -> 0
                }
                if (penalty == 0) return roll
                if (penalty < bestPenalty) {
                    fallback = roll
                    bestPenalty = penalty
                }
            }
            // Independent candidates avoid favouring the seed immediately after a rejected draw.
            roll = prepare(selected, resolve, nextSeed())
        }
        return fallback ?: roll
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
