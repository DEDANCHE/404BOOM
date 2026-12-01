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
        Rule("Tom", 3, setOf("tom", "toms", "lt", "mt", "ht", "floortom", "lowtom", "midtom", "hightom"), listOf("LT", "MT", "HT")),
        Rule("Cymbal", 7, setOf("crash", "cymbal", "cymbals", "cym", "cc", "ride", "rc", "splash", "china"), listOf("CC", "RC", "OH")),
        Rule("Perc", 8, setOf("perc", "percs", "percussion", "shaker", "conga", "bongo", "cowbell", "cb", "agogo", "clave", "claves", "guiro", "cuica", "tamb", "tambourine", "block"), listOf("RS", "MT", "HT", "LT")),
        Rule("Bass", 17, setOf("bass", "sub", "808bass", "acid"), listOf("LT", "BD")),
        Rule("FX", 13, setOf("fx", "sfx", "noise", "riser", "sweep", "zap"), listOf("RC", "CC", "OH"))
    )

    fun classifyFileName(fileName: String): Triple<String, Int, List<String>> {
        val clean = fileName.lowercase(Locale.ROOT)
            .replace('-', ' ')
            .replace('_', ' ')
            .replace('.', ' ')
        val tokens = clean.split(Regex("[^a-z0-9]+")).filter { it.isNotEmpty() }.toSet()

        for (rule in RULES) {
            for (k in rule.keywords) {
                if (tokens.contains(k) || (k.length >= 4 && clean.contains(k))) {
                    return Triple(rule.categoryLabel, rule.rolandCategory, rule.preferredPads)
                }
            }
        }
        return Triple("Other", 0, emptyList())
    }

    data class DiscoveredSample(
        val name: String,
        val audioData: ShortArray,
        val sampleRate: Int,
        val channels: Int
    )

    fun smartAssignSamplesToPads(
        samples: List<DiscoveredSample>,
        machine: MachineType
    ): Map<Int, DiscoveredSample> {
        val padIds = if (machine == MachineType.TR_6S) KitData.TR6S_PADS else KitData.TR8S_PADS
        val assigned = mutableMapOf<Int, DiscoveredSample>()
        val leftover = mutableListOf<DiscoveredSample>()

        for (s in samples) {
            val (_, _, prefPads) = classifyFileName(s.name)
            var placed = false
            for (pid in prefPads) {
                val idx = padIds.indexOf(pid)
                if (idx != -1 && !assigned.containsKey(idx)) {
                    assigned[idx] = s
                    placed = true
                    break
                }
            }
            if (!placed) {
                leftover.add(s)
            }
        }

        for (s in leftover) {
            for (idx in padIds.indices) {
                if (!assigned.containsKey(idx)) {
                    assigned[idx] = s
                    break
                }
            }
        }

        return assigned
    }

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
