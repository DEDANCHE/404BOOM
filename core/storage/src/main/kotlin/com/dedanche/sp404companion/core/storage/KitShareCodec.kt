package com.dedanche.sp404companion.core.storage

import com.dedanche.sp404companion.core.audio.AdditiveDrumGenre
import com.dedanche.sp404companion.core.audio.AsianPercGenre
import com.dedanche.sp404companion.core.audio.ChipDrumSynth
import com.dedanche.sp404companion.core.audio.FmDrumGenre
import com.dedanche.sp404companion.core.audio.KitDynamicsMode
import com.dedanche.sp404companion.core.audio.KitFlavor
import com.dedanche.sp404companion.core.audio.TempoLimits
import com.dedanche.sp404companion.core.audio.HybridDrumGenre
import com.dedanche.sp404companion.core.audio.KitPad
import com.dedanche.sp404companion.core.audio.KitShapingConfig
import com.dedanche.sp404companion.core.audio.MalletGenre
import com.dedanche.sp404companion.core.audio.MasterColorMode
import com.dedanche.sp404companion.core.audio.MembraneDrumGenre
import com.dedanche.sp404companion.core.audio.MusicalScale
import com.dedanche.sp404companion.core.audio.ArcadeGenre
import com.dedanche.sp404companion.core.audio.GlitchGenre
import com.dedanche.sp404companion.core.audio.ReggaeSkankGenre
import com.dedanche.sp404companion.core.audio.SfxGenre
import com.dedanche.sp404companion.core.audio.Sub808Synth
import com.dedanche.sp404companion.core.audio.VintageDrumSynth
import com.dedanche.sp404companion.core.audio.TailLimitMode
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.util.Base64
import java.util.Locale
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream

data class SharedPadSnapshot(val slot: StoredPadSlot, val pcmChecksum: Int, val legacyRenderMode: Boolean = false)

data class DecodedKitShareCode(
    val engineTag: String,
    val genreName: String,
    val rootNote: Int,
    val scale: MusicalScale,
    val bpm: Int,
    val seedHex: String,
    val lockMask: Int,
    val shaping: KitShapingConfig? = null,
    val padSnapshot: List<SharedPadSnapshot>? = null
)

object KitShareCodec {
    private const val LEGACY_PREFIX = "SP404K1"
    private const val PREFIX = "SP404K2"
    private const val SNAPSHOT_PREFIX = "SP404K3"
    private const val MAX_CODE_CHARS = 90_000
    private const val MAX_SNAPSHOT_BYTES = 256 * 1024
    private val VALID_PREFIXES = setOf(PREFIX, LEGACY_PREFIX, SNAPSHOT_PREFIX)
    private val VALID_ENGINE_TAGS = setOf(
        "VA", "808", "FM", "HYB", "CHP", "ADD", "LAT", "PER",
        "BD", "SN", "CB", "HH", "HC", "SK", "SFX", "ARC", "GLT", "PRC", "DRM", "AFR", "ASI", "MLT", "OLD"
    )
    private val legacyShareEngines = setOf("FM", "PRC", "OLD")
    private val snapshotEngines = setOf(
        "VA", "808", "HYB", "ADD", "LAT", "AFR", "ASI",
        "BD", "SN", "CB", "HH", "HC", "SK", "SFX", "ARC", "GLT", "CHP", "MLT"
    ) + legacyShareEngines

    private fun acceptsSnapshotPatch(engineTag: String, pad: KitPad): Boolean = when (engineTag) {
        "VA" -> pad.drumPatch != null || pad.sub808Patch != null
        "808" -> pad.sub808Patch != null
        "CHP" -> pad.chipPatch != null
        "MLT" -> pad.malletPatch?.refined == true
        "SK" -> pad.skankPatch != null
        "SFX" -> pad.sfxPatch != null
        "ARC" -> pad.arcadePatch != null
        "GLT" -> pad.glitchPatch != null
        "FM" -> pad.fmPatch != null
        "HYB" -> pad.hybridPatch != null && pad.modalPatch == null
        "ADD" -> pad.additivePatch != null
        "LAT" -> pad.percPatch != null
        "PRC" -> pad.membranePatch != null
        "AFR" -> pad.africanPercPatch != null
        "ASI" -> pad.asianPercPatch != null
        "OLD" -> pad.vintageDrumPatch != null
        else -> true
    }

    fun supportsSnapshot(engineTag: String): Boolean = engineTag in snapshotEngines

    fun isPortableCode(engineTag: String, code: String): Boolean {
        val tag = engineTag.uppercase(Locale.ROOT)
        return when {
            tag == "MDL" || code.isBlank() -> false
            tag == "MLT" -> code.startsWith("$SNAPSHOT_PREFIX|MLT|") && decode(code)?.padSnapshot != null
            tag !in snapshotEngines || code.startsWith("$SNAPSHOT_PREFIX|") -> true
            tag in legacyShareEngines -> code.startsWith("$PREFIX|$tag|") || code.startsWith("$LEGACY_PREFIX|$tag|")
            else -> false
        }
    }

    fun encodeSnapshot(
        engineTag: String,
        genreEnumName: String,
        rootNote: Int,
        scale: MusicalScale,
        bpm: Int,
        seedHex: String,
        pads: List<PadSlotData>,
        shaping: KitShapingConfig
    ): String {
        if (engineTag !in snapshotEngines || pads.map { it.index } != (0..15).toList()) return ""
        val snapshot = JSONArray()
        for (slot in pads) {
            val pad = slot.kitPad
            if (!acceptsSnapshotPatch(engineTag, pad)) return ""
            if (pad.renderRecipe == null || pad.pcm.isEmpty() || pad.stereoPcm != null) return ""
            if (pad.name.isBlank() || pad.name.length > 128 || pad.muteGroup !in 0..16) return ""
            val patch = PadPatchStorage.encode(pad) ?: return ""
            snapshot.put(
                JSONObject()
                    .put("name", pad.name)
                    .put("mute", pad.muteGroup)
                    .put("patch", patch)
                    .put("pcmChecksum", pad.pcm.contentHashCode())
            )
        }
        val bytes = snapshot.toString().toByteArray(Charsets.UTF_8)
        if (bytes.size > MAX_SNAPSHOT_BYTES) return ""
        val compressed = ByteArrayOutputStream()
        GZIPOutputStream(compressed).use { it.write(bytes) }
        val payload = Base64.getUrlEncoder().withoutPadding().encodeToString(compressed.toByteArray())
        val header = encode(engineTag, genreEnumName, rootNote, scale, bpm, seedHex, pads, shaping)
        val code = SNAPSHOT_PREFIX + header.removePrefix(PREFIX) + "|" + payload
        return code.takeIf { it.length <= MAX_CODE_CHARS }.orEmpty()
    }

    fun encode(
        engineTag: String,
        genreEnumName: String,
        rootNote: Int,
        scale: MusicalScale,
        bpm: Int,
        seedHex: String,
        pads: List<PadSlotData>,
        shaping: KitShapingConfig = KitShapingConfig()
    ): String {
        var lockMask = 0
        pads.forEach { slot ->
            if (slot.isLocked && slot.index in 0..15) {
                lockMask = lockMask or (1 shl slot.index)
            }
        }
        val cleanEngine = engineTag.replace("|", "").replace("\r", "").replace("\n", "").trim()
        val cleanGenre = genreEnumName.replace("|", "").replace("\r", "").replace("\n", "").trim()
        if (cleanEngine.equals("MDL", ignoreCase = true)) return ""
        val cleanSeed = seedHex.replace("|", "").replace("\r", "").replace("\n", "").trim()
        val keyName = Sub808Synth.noteName(rootNote)
        val maskHex = "%04X".format(Locale.ROOT, lockMask)
        return "$PREFIX|$cleanEngine|$cleanGenre|$keyName|${scale.name}|${TempoLimits.clamp(bpm)}|$cleanSeed|$maskHex|${shaping.dynamics.name}|${shaping.tailLimit.name}|${shaping.masterColor.name}"
    }

    fun decode(raw: String): DecodedKitShareCode? {
        if (raw.length > MAX_CODE_CHARS) return null
        val clean = raw.trim()
        val parts = clean.split("|").map { it.trim() }
        if (parts.size < 7 || parts[0] !in VALID_PREFIXES) return null
        if (parts[0] == LEGACY_PREFIX && parts.size !in 7..8) return null
        val exact = parts[0] == SNAPSHOT_PREFIX
        val engineTag = parts[1].uppercase(Locale.ROOT)
        if (engineTag !in VALID_ENGINE_TAGS) return null
        if (exact && engineTag !in snapshotEngines) return null
        val genreName = parts[2]
        if (engineTag == "VA" && KitFlavor.fromSaved(genreName) == null) return null
        if (engineTag == "FM" && FmDrumGenre.entries.none { it.name == genreName }) return null
        if (engineTag == "MLT" && (!exact || MalletGenre.entries.none { it.name == genreName })) return null
        if (engineTag == "HYB" && HybridDrumGenre.entries.none { it.name == genreName }) return null
        if (engineTag == "OLD" && VintageDrumSynth.parseGenreOrNull(genreName) == null) return null
        if (engineTag == "ADD" && AdditiveDrumGenre.entries.none { it.name == genreName }) return null
        if ((engineTag == "PRC" || engineTag == "DRM") && MembraneDrumGenre.entries.none { it.name == genreName }) return null
        if (engineTag == "ASI" && AsianPercGenre.entries.none { it.name == genreName }) return null
        if (engineTag == "SK" && ReggaeSkankGenre.entries.none { it.name == genreName }) return null
        if (engineTag == "SFX" && SfxGenre.entries.none { it.name == genreName }) return null
        if (engineTag == "ARC" && ArcadeGenre.entries.none { it.name == genreName }) return null
        if (engineTag == "GLT" && GlitchGenre.entries.none { it.name == genreName }) return null
        if (engineTag == "CHP" && ChipDrumSynth.parseGenreOrNull(genreName) == null) return null
        if (!exact && engineTag == "CHP") return null
        val rootNote = parseKeyName(parts[3]) ?: 36
        val scale = runCatching { MusicalScale.valueOf(parts[4]) }.getOrElse { MusicalScale.NATURAL_MINOR }
        val bpm = parts[5].toIntOrNull()?.let(TempoLimits::clamp) ?: 120
        val rawSeed = parts[6].uppercase(Locale.ROOT).removePrefix("0X").filter { it in '0'..'9' || it in 'A'..'F' }
        val seedHex = if (rawSeed.isEmpty()) "0404" else rawSeed.take(4).padStart(4, '0')
        val parsedLockMask = parts.getOrNull(7)?.toIntOrNull(16)
        if (parsedLockMask != null && parsedLockMask < 0) return null
        val lockMask = (parsedLockMask ?: 0) and 0xFFFF
        val shaping = if (parts[0] != LEGACY_PREFIX) {
            if (parts.size != (if (exact) 12 else 11)) return null
            runCatching {
                KitShapingConfig(
                    dynamics = KitDynamicsMode.valueOf(parts[8]),
                    tailLimit = TailLimitMode.valueOf(parts[9]),
                    seed = seedHex.toInt(16),
                    masterColor = MasterColorMode.valueOf(parts[10])
                )
            }.getOrNull() ?: return null
        } else null
        val padSnapshot = if (exact) (decodeSnapshot(parts[11], lockMask, engineTag) ?: return null) else null
        return DecodedKitShareCode(
            engineTag = engineTag,
            genreName = genreName,
            rootNote = rootNote,
            scale = scale,
            bpm = bpm,
            seedHex = seedHex,
            lockMask = lockMask,
            shaping = shaping,
            padSnapshot = padSnapshot
        )
    }

    private fun decodeSnapshot(payload: String, lockMask: Int, engineTag: String): List<SharedPadSnapshot>? = runCatching {
        val compressed = Base64.getUrlDecoder().decode(payload)
        val data = GZIPInputStream(compressed.inputStream()).use {
            PcmStorageIo.readBoundedBytes(it, MAX_SNAPSHOT_BYTES)
        } ?: return null
        val pads = JSONArray(data.toString(Charsets.UTF_8))
        if (pads.length() != 16) return null
        List(16) { index ->
            val entry = pads.getJSONObject(index)
            val locked = lockMask and (1 shl index) != 0
            val name = entry.getString("name")
            val mute = entry.getInt("mute")
            if (name.isBlank() || name.length > 128 || mute !in 0..16) return null
            val patch = entry.getString("patch")
            val render = JSONObject(patch).optJSONObject("render") ?: return null
            val legacyRenderMode = !render.has("interactive")
            if (engineTag == "MLT" && legacyRenderMode) return null
            if (!legacyRenderMode && render.get("interactive") !is Boolean) return null
            val pad = PadPatchStorage.restoreSnapshot(KitPad(index, name, ShortArray(0), muteGroup = mute), patch)
                ?: return null
            if (!acceptsSnapshotPatch(engineTag, pad)) return null
            val slot = StoredPadSlot(index, pad, isLocked = locked)
            SharedPadSnapshot(slot, entry.getInt("pcmChecksum"), legacyRenderMode)
        }
    }.getOrNull()

    private fun parseKeyName(token: String): Int? {
        for (note in 24..84) {
            if (Sub808Synth.noteName(note).equals(token, ignoreCase = true)) return note
        }
        return null
    }
}
