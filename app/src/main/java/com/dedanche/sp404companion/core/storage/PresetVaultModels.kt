package com.dedanche.sp404companion.core.storage

import com.dedanche.sp404companion.core.audio.GroovePattern
import com.dedanche.sp404companion.core.audio.KitPad
import com.dedanche.sp404companion.core.audio.KitShapingConfig
import com.dedanche.sp404companion.core.audio.MusicalScale
import java.util.Locale

data class SavedUserKit(
    val id: String,
    val name: String,
    val engineTag: String,      // VA, 808, FM, MDL, ADD, LAT, SFX2, CUI, CLG, BD, SN, CB, HH, DRM, AFR, ASI, MLT...
    val genreShort: String,
    val genreEnumName: String = "",
    val seedHex: String,
    val rootNote: Int,
    val scale: MusicalScale,
    val suggestedBpm: Int,
    val shareCode: String,
    val createdAtMs: Long,
    val padNames: List<String>,
    val padMuteGroups: List<Int>,
    val padLocked: List<Boolean>,
    val isFavorite: Boolean = false,
    val tags: List<String> = emptyList(),
    val audioRevision: String = "",
    val padPatches: List<String?> = emptyList(),
    val stereoMask: Int? = null
)

data class BatchBankEntry(
    val bankChar: Char,         // 'A'..'J'
    val engineTag: String,
    val genreLabel: String,
    val seedHex: String,
    val suggestedBpm: Int,
    val is808Kit: Boolean,
    val pads: List<KitPad>,
    val sourceCollectorBankIndex: Int? = null,
    val shapingConfig: KitShapingConfig? = null,
    val groovePattern: GroovePattern? = null
)

object PresetVaultFilter {
    private val GENRE_SPLIT_REGEX = Regex("[^A-Z0-9]+")
    private val TAG_CLEAN_REGEX = Regex("[^A-Z0-9_-]")
    private val DIACRITICS_REGEX = Regex("\\p{InCombiningDiacriticalMarks}+")

    internal fun stripDiacritics(text: String): String =
        DIACRITICS_REGEX.replace(java.text.Normalizer.normalize(text, java.text.Normalizer.Form.NFD), "")

    fun buildDefaultTags(
        engineTag: String,
        genreShort: String,
        bpm: Int,
        scale: MusicalScale,
        extraTags: List<String> = emptyList()
    ): List<String> {
        val raw = mutableListOf<String>()
        raw.add(stripDiacritics(engineTag).uppercase(Locale.ROOT))
        stripDiacritics(genreShort).uppercase(Locale.ROOT)
            .split(GENRE_SPLIT_REGEX)
            .filter { it.length >= 2 }
            .take(2)
            .forEach { raw.add(it) }
        raw.add("${bpm}BPM")
        raw.add(scale.name.substringBefore('_').uppercase(Locale.ROOT))
        extraTags.forEach { token ->
            val clean = stripDiacritics(token.trim()).uppercase(Locale.ROOT).replace(TAG_CLEAN_REGEX, "").take(16)
            if (clean.isNotEmpty()) raw.add(clean)
        }
        return raw.distinct().take(8)
    }

    fun filterKits(
        kits: List<SavedUserKit>,
        query: String,
        favoritesOnly: Boolean
    ): List<SavedUserKit> {
        val q = query.trim().uppercase(Locale.ROOT).removePrefix("#")
        return kits.filter { kit ->
            if (favoritesOnly && !kit.isFavorite) return@filter false
            if (q.isEmpty()) return@filter true
            kit.name.uppercase(Locale.ROOT).contains(q) ||
                kit.engineTag.uppercase(Locale.ROOT).contains(q) ||
                kit.genreShort.uppercase(Locale.ROOT).contains(q) ||
                kit.seedHex.uppercase(Locale.ROOT).contains(q) ||
                "${kit.suggestedBpm}BPM".contains(q) ||
                kit.tags.any { it.uppercase(Locale.ROOT).contains(q) }
        }.sortedWith(compareByDescending<SavedUserKit> { it.isFavorite }.thenByDescending { it.createdAtMs })
    }
}
