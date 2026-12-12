package com.dedanche.sp404companion.core.trxs

import java.util.Locale

object TrSampleClassifier {

    data class Rule(
        val categoryLabel: String,
        val rolandCategory: Int,
        val keywords: Set<String>,
        val preferredPads: List<String>
    )

    private val RULES = listOf(
        Rule("Open Hat", 6, setOf("open", "oh", "ohh", "ophat", "openhat"), listOf("OH", "CH")),
        Rule("Closed Hat", 6, setOf("closed", "ch", "chh", "hh", "hat", "hats", "hihat", "hihats", "closedhat"), listOf("CH", "OH")),
        Rule("Kick", 1, setOf("kick", "kicks", "kik", "bd", "bassdrum", "kck", "subkick"), listOf("BD")),
        Rule("Snare", 2, setOf("snare", "snares", "sd", "snr", "sn"), listOf("SD")),
        Rule("Clap", 5, setOf("clap", "claps", "clp", "hc", "handclap"), listOf("HC", "RS")),
        Rule("Rim", 4, setOf("rim", "rimshot", "rs", "stick", "sidestick"), listOf("RS", "HC")),
        Rule("Tom", 3, setOf("tom", "toms", "tomh", "tomm", "toml", "tmh", "tmm", "tml", "lt", "mt", "ht", "floortom", "lowtom", "midtom", "hightom"), listOf("LT", "MT", "HT")),
        Rule("Cymbal", 7, setOf("crash", "cymbal", "cymbals", "cym", "cc", "ride", "ridl", "ridh", "rc", "splash", "china"), listOf("CC", "RC", "OH")),
        Rule("Perc", 8, setOf("perc", "percs", "prc", "shk", "cabasa", "timbale", "timbales", "percussion", "shaker", "conga", "bongo", "cowbell", "cb", "agogo", "clave", "claves", "guiro", "cuica", "tamb", "tambourine", "block"), listOf("RS", "MT", "HT", "LT")),
        Rule("Bass", 17, setOf("bass", "sub", "808bass", "acid"), listOf("LT", "BD")),
        Rule("FX", 13, setOf("fx", "sfx", "noise", "riser", "sweep", "zap"), listOf("RC", "CC", "OH"))
    )

    private val tokenSeparator = Regex("[^a-z0-9]+")
    // Roland SD ZIP names encode the destination before the free-form sample name.
    private val sdSlot = Regex("""^(\d{2})_(bd|sd|lt|mt|ht|rs|hc|ch|oh|cc|rc)_""")
    private val voicePrefixes = mapOf(
        "bd" to 1, "sn" to 2, "hc" to 5, "tom" to 3, "rim" to 4, "cym" to 7,
        "prc" to 8, "shk" to 8, "cb" to 8, "mlt" to 8, "sub" to 17
    )

    fun classifyFileName(fileName: String): Triple<String, Int, List<String>> {
        val lower = fileName.lowercase(Locale.ROOT)
        sdSlot.find(lower)?.let { match ->
            val index = match.groupValues[1].toInt() - 1
            val pad = match.groupValues[2].uppercase(Locale.ROOT)
            if (KitData.TR8S_PADS.getOrNull(index) == pad || KitData.TR6S_PADS.getOrNull(index) == pad) {
                val rule = RULES.first { match.groupValues[2] in it.keywords }
                return Triple(rule.categoryLabel, rule.rolandCategory, listOf(pad) + (rule.preferredPads - pad))
            }
        }
        val clean = lower
            .replace('-', ' ')
            .replace('_', ' ')
            .replace('.', ' ')
        val tokens = clean.split(tokenSeparator)
            .map { it.trimEnd(Char::isDigit) }
            .filter { it.isNotEmpty() }
            .toSet()
        val prefix = tokens.firstOrNull()
        if (prefix == "ohh") return Triple("Open Hat", 6, listOf("OH", "CH"))
        if (prefix == "chh") return Triple("Closed Hat", 6, listOf("CH", "OH"))
        val category = voicePrefixes[prefix]
        val rule = RULES.firstOrNull { rule ->
            if (category != null) rule.rolandCategory == category
            else rule.keywords.any { it in tokens || (it.length >= 4 && clean.contains(it)) }
        } ?: return Triple("Other", 0, emptyList())
        val pads = when {
            rule.rolandCategory == 7 && tokens.any { it in rideNames } -> listOf("RC", "CC", "OH")
            rule.rolandCategory == 3 && tokens.any { it in highTomNames } -> listOf("HT", "MT", "LT")
            rule.rolandCategory == 3 && tokens.any { it in midTomNames } -> listOf("MT", "LT", "HT")
            else -> rule.preferredPads
        }
        return Triple(rule.categoryLabel, rule.rolandCategory, pads)
    }

    private val rideNames = setOf("ride", "ridl", "ridh", "rc")
    private val highTomNames = setOf("h", "ht", "high", "hi", "hightom", "tomh", "tmh")
    private val midTomNames = setOf("m", "mt", "mid", "middle", "midtom", "tomm", "tmm")

    /** Give exact matches priority. A rejected file never consumes a pad or gets decoded twice. */
    internal inline fun <T, R : Any> mapFolder(
        padIds: List<String>, candidates: List<T>, name: (T) -> String, decode: (T) -> R?
    ): Map<Int, R> {
        val mapped = linkedMapOf<Int, R>()
        val remaining = candidates.mapTo(java.util.LinkedList()) { it to classifyFileName(name(it)).third }
        for (pass in 0..2) {
            val iterator = remaining.iterator()
            while (iterator.hasNext() && mapped.size < padIds.size) {
                val (candidate, preferred) = iterator.next()
                val index = when (pass) {
                    0 -> preferred.firstOrNull()?.let { padIds.indexOf(it) }?.takeIf { it >= 0 && it !in mapped }
                    1 -> preferred.firstNotNullOfOrNull { id -> padIds.indexOf(id).takeIf { it >= 0 && it !in mapped } }
                    else -> padIds.indices.firstOrNull { it !in mapped }
                } ?: continue
                iterator.remove()
                val sample = decode(candidate) ?: continue
                mapped[index] = sample
            }
        }
        return mapped
    }

    data class DiscoveredSample(
        val name: String,
        val audioData: ShortArray,
        val sampleRate: Int,
        val channels: Int
    )

    /**
     * Predicts the best pad slot index and Roland category for dropping a single named sample
     * into an existing TR-6S or TR-8S kit: prefers the first empty preferred pad, then the first
     * empty pad in the kit, then overwrites the preferred pad or [fallbackSelectedIdx].
     */
    fun findDropTargetSlot(kit: KitData, sampleName: String, fallbackSelectedIdx: Int = 0): Pair<Int, Int> {
        val padCount = kit.padCount.coerceAtMost(kit.slots.size).coerceAtLeast(1)
        val padIds = (0 until padCount).map { kit.slots[it].padId }
        val (_, rolandCat, prefPads) = classifyFileName(sampleName)

        // 1. First free preferred pad
        for (pid in prefPads) {
            val idx = padIds.indexOf(pid)
            if (idx in 0 until padCount && !kit.slots[idx].isUserSample) {
                val cat = if (rolandCat != 0) rolandCat else (KitData.DEFAULT_PAD_CATEGORIES[pid] ?: 0)
                return idx to cat
            }
        }
        // 2. First free pad in kit
        val firstEmpty = (0 until padCount).firstOrNull { !kit.slots[it].isUserSample }
        if (firstEmpty != null) {
            val pid = kit.slots[firstEmpty].padId
            val cat = if (rolandCat != 0) rolandCat else (KitData.DEFAULT_PAD_CATEGORIES[pid] ?: 0)
            return firstEmpty to cat
        }
        // 3. Kit full: overwrite preferred pad if present, else fallbackSelectedIdx
        for (pid in prefPads) {
            val idx = padIds.indexOf(pid)
            if (idx in 0 until padCount) {
                val cat = if (rolandCat != 0) rolandCat else (KitData.DEFAULT_PAD_CATEGORIES[pid] ?: 0)
                return idx to cat
            }
        }
        val safeFallback = fallbackSelectedIdx.coerceIn(0, padCount - 1)
        val pid = kit.slots[safeFallback].padId
        val cat = if (rolandCat != 0) rolandCat else (KitData.DEFAULT_PAD_CATEGORIES[pid] ?: 0)
        return safeFallback to cat
    }
}
