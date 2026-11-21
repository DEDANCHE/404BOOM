package com.dedanche.sp404companion.core.storage

import android.content.Context
import com.dedanche.sp404companion.core.audio.AdditiveDrumGenre
import com.dedanche.sp404companion.core.audio.ChipDrumGenre
import com.dedanche.sp404companion.core.audio.ChokeGroups
import com.dedanche.sp404companion.core.audio.ChordStabGenre
import com.dedanche.sp404companion.core.audio.CircuitBentGenre
import com.dedanche.sp404companion.core.audio.DubSirenGenre
import com.dedanche.sp404companion.core.audio.FmDrumGenre
import com.dedanche.sp404companion.core.audio.HandPercGenre
import com.dedanche.sp404companion.core.audio.HybridKitGenre
import com.dedanche.sp404companion.core.audio.KitDynamicsMode
import com.dedanche.sp404companion.core.audio.AfricanPercGenre
import com.dedanche.sp404companion.core.audio.AsianPercGenre
import com.dedanche.sp404companion.core.audio.BrassHornGenre
import com.dedanche.sp404companion.core.audio.ClubStabGenre
import com.dedanche.sp404companion.core.audio.KitFlavor
import com.dedanche.sp404companion.core.audio.KitPad
import com.dedanche.sp404companion.core.audio.MasterColorMode
import com.dedanche.sp404companion.core.audio.MembraneDrumGenre
import com.dedanche.sp404companion.core.audio.ModalDrumGenre
import com.dedanche.sp404companion.core.audio.MusicalScale
import com.dedanche.sp404companion.core.audio.Sub808Genre
import com.dedanche.sp404companion.core.audio.SuperPluckGenre
import com.dedanche.sp404companion.core.audio.TailLimitMode
import com.dedanche.sp404companion.core.usb.BusFxRoutingMode
import com.dedanche.sp404companion.core.usb.UsbExportTarget
import com.dedanche.sp404companion.core.usb.UsbMidiLiveTarget
import com.dedanche.sp404companion.ui.viewmodel.AsciiTheme
import com.dedanche.sp404companion.ui.viewmodel.GeneratorUiState
import com.dedanche.sp404companion.ui.viewmodel.PadSlotUi
import com.dedanche.sp404companion.ui.viewmodel.ScreenOrientationMode
import com.dedanche.sp404companion.ui.viewmodel.emptyCollectorBank
import org.json.JSONArray
import org.json.JSONObject
import com.dedanche.sp404companion.core.audio.GroovePreset
import java.io.File
import java.util.Locale

data class RestoredAppSnapshot(
    val selectedDrumGenre: KitFlavor,
    val selected808Genre: Sub808Genre,
    val selectedFmGenre: FmDrumGenre,
    val selectedModalGenre: ModalDrumGenre,
    val selectedChipGenre: ChipDrumGenre,
    val selectedAdditiveGenre: AdditiveDrumGenre,
    val selectedChordGenre: ChordStabGenre,
    val selectedPercGenre: HandPercGenre,
    val selectedSfxGenre: DubSirenGenre,
    val selectedBentGenre: CircuitBentGenre,
    val selectedMembraneGenre: MembraneDrumGenre,
    val selectedBrassGenre: BrassHornGenre,
    val selectedPluckGenre: SuperPluckGenre,
    val selectedClubStabGenre: ClubStabGenre,
    val selectedAfricanPercGenre: AfricanPercGenre,
    val selectedAsianPercGenre: AsianPercGenre,
    val selectedHybridGenre: HybridKitGenre,
    val selectedScale: MusicalScale,
    val rootNote: Int,
    val drumSeedHex: String,
    val sub808SeedHex: String,
    val fmSeedHex: String,
    val modalSeedHex: String,
    val chipSeedHex: String,
    val additiveSeedHex: String,
    val chordSeedHex: String,
    val percSeedHex: String,
    val sfxSeedHex: String,
    val bentSeedHex: String,
    val hybridSeedHex: String,
    val membraneSeedHex: String,
    val brassSeedHex: String,
    val pluckSeedHex: String,
    val clubStabSeedHex: String,
    val africanPercSeedHex: String,
    val asianPercSeedHex: String,
    val exportTarget: UsbExportTarget,
    val busFxMode: BusFxRoutingMode,
    val midiLiveTarget: UsbMidiLiveTarget,
    val tailLimitMode: TailLimitMode,
    val dynamicsMode: KitDynamicsMode,
    val masterColorMode: MasterColorMode,
    val orientationMode: ScreenOrientationMode,
    val targetProject: Int,
    val keepLocksOnGenreChange: Boolean,
    val autoRollOnGenreChange: Boolean,
    val asciiTheme: AsciiTheme,
    val hapticsEnabled: Boolean,
    val drumPads: List<PadSlotUi>,
    val sub808Pads: List<PadSlotUi>,
    val fmPads: List<PadSlotUi>,
    val modalPads: List<PadSlotUi>,
    val chipPads: List<PadSlotUi>,
    val additivePads: List<PadSlotUi>,
    val chordPads: List<PadSlotUi>,
    val percPads: List<PadSlotUi>,
    val sfxPads: List<PadSlotUi>,
    val bentPads: List<PadSlotUi>,
    val hybridPads: List<PadSlotUi>,
    val membranePads: List<PadSlotUi>,
    val brassPads: List<PadSlotUi>,
    val pluckPads: List<PadSlotUi>,
    val clubStabPads: List<PadSlotUi>,
    val africanPercPads: List<PadSlotUi>,
    val asianPercPads: List<PadSlotUi>,
    val collectorBanks: List<List<PadSlotUi>> = emptyList(),
    val activeCollectorBankIndex: Int = 0,
    val resolvedDrumGenre: KitFlavor? = null,
    val resolved808Genre: Sub808Genre? = null,
    val resolvedFmGenre: FmDrumGenre? = null,
    val resolvedModalGenre: ModalDrumGenre? = null,
    val resolvedChipGenre: ChipDrumGenre? = null,
    val resolvedAdditiveGenre: AdditiveDrumGenre? = null,
    val resolvedChordGenre: ChordStabGenre? = null,
    val resolvedPercGenre: HandPercGenre? = null,
    val resolvedSfxGenre: DubSirenGenre? = null,
    val resolvedBentGenre: CircuitBentGenre? = null,
    val resolvedHybridGenre: HybridKitGenre? = null,
    val resolvedMembraneGenre: MembraneDrumGenre? = null,
    val resolvedBrassGenre: BrassHornGenre? = null,
    val resolvedPluckGenre: SuperPluckGenre? = null,
    val resolvedClubStabGenre: ClubStabGenre? = null,
    val resolvedAfricanPercGenre: AfricanPercGenre? = null,
    val resolvedAsianPercGenre: AsianPercGenre? = null,
    val groovePreset: GroovePreset = GroovePreset.AUTO,
    val grooveBpmOverride: Int? = null,
    val grooveSwingOverride: Int? = null,
    val customGrooveSteps: List<List<Int>>? = null
)

class LocalKitStorage internal constructor(private val filesDir: File) {
    constructor(context: Context) : this(context.applicationContext.filesDir)

    data class DeferredAppPads(
        val sub808Pads: List<PadSlotUi>,
        val fmPads: List<PadSlotUi>,
        val modalPads: List<PadSlotUi>,
        val chipPads: List<PadSlotUi>,
        val additivePads: List<PadSlotUi>,
        val chordPads: List<PadSlotUi>,
        val percPads: List<PadSlotUi>,
        val sfxPads: List<PadSlotUi>,
        val bentPads: List<PadSlotUi>,
        val hybridPads: List<PadSlotUi>,
        val membranePads: List<PadSlotUi>,
        val brassPads: List<PadSlotUi>,
        val pluckPads: List<PadSlotUi>,
        val clubStabPads: List<PadSlotUi>,
        val africanPercPads: List<PadSlotUi>,
        val asianPercPads: List<PadSlotUi>,
        val collectorBanks: List<List<PadSlotUi>>,
        val activeCollectorBankIndex: Int
    )

    private val stateFile = File(filesDir, "sp404_ascii_state.json")
    private val kitDir = File(filesDir, "current_kit").apply { mkdirs() }
    private val ioLock = Any()
    private data class SavedPad(val file: File, val mono: ShortArray, val stereo: ShortArray?)
    private val savedPads = mutableMapOf<String, SavedPad>()
    private val versionedPcm = Regex("audio_[0-9a-f-]{36}(_stereo)?[.]pcm")

    fun save(state: GeneratorUiState) {
        synchronized(ioLock) {
            val nextPads = mutableMapOf<String, SavedPad>()
            val newFiles = mutableListOf<File>()
            val result = runCatching {
                val root = JSONObject().apply {
                    put("selectedDrumGenre", state.selectedDrumGenre.name)
                    put("selected808Genre", state.selected808Genre.name)
                    put("selectedFmGenre", state.selectedFmGenre.name)
                    put("selectedModalGenre", state.selectedModalGenre.name)
                    put("selectedChipGenre", state.selectedChipGenre.name)
                    put("selectedAdditiveGenre", state.selectedAdditiveGenre.name)
                    put("selectedChordGenre", state.selectedChordGenre.name)
                    put("selectedPercGenre", state.selectedPercGenre.name)
                    put("selectedSfxGenre", state.selectedSfxGenre.name)
                    put("selectedBentGenre", state.selectedBentGenre.name)
                    put("selectedMembraneGenre", state.selectedMembraneGenre.name)
                    put("selectedBrassGenre", state.selectedBrassGenre.name)
                    put("selectedPluckGenre", state.selectedPluckGenre.name)
                    put("selectedClubStabGenre", state.selectedClubStabGenre.name)
                    put("selectedAfricanPercGenre", state.selectedAfricanPercGenre.name)
                    put("selectedAsianPercGenre", state.selectedAsianPercGenre.name)
                    put("selectedHybridGenre", state.selectedHybridGenre.name)
                    put("selectedScale", state.selectedScale.name)
                    put("rootNote", state.rootNote)
                    put("drumSeedHex", state.drumSeedHex)
                    put("sub808SeedHex", state.sub808SeedHex)
                    put("fmSeedHex", state.fmSeedHex)
                    put("modalSeedHex", state.modalSeedHex)
                    put("chipSeedHex", state.chipSeedHex)
                    put("additiveSeedHex", state.additiveSeedHex)
                    put("chordSeedHex", state.chordSeedHex)
                    put("percSeedHex", state.percSeedHex)
                    put("sfxSeedHex", state.sfxSeedHex)
                    put("bentSeedHex", state.bentSeedHex)
                    put("hybridSeedHex", state.hybridSeedHex)
                    put("membraneSeedHex", state.membraneSeedHex)
                    put("brassSeedHex", state.brassSeedHex)
                    put("pluckSeedHex", state.pluckSeedHex)
                    put("clubStabSeedHex", state.clubStabSeedHex)
                    put("africanPercSeedHex", state.africanPercSeedHex)
                    put("asianPercSeedHex", state.asianPercSeedHex)
                    put("exportTarget", state.exportTarget.name)
                    put("busFxMode", state.busFxMode.name)
                    put("midiLiveTarget", state.midiLiveTarget.name)
                    put("tailLimitMode", state.tailLimitMode.name)
                    put("dynamicsMode", state.dynamicsMode.name)
                    put("masterColorMode", state.masterColorMode.name)
                    put("orientationMode", state.orientationMode.name)
                    put("targetProject", state.targetProject)
                    put("keepLocksOnGenreChange", state.keepLocksOnGenreChange)
                    put("autoRollOnGenreChange", state.autoRollOnGenreChange)
                    put("asciiTheme", state.asciiTheme.name)
                    put("hapticsEnabled", state.hapticsEnabled)
                    put("resolvedDrumGenre", state.resolvedDrumGenre.name)
                    put("resolved808Genre", state.resolved808Genre.name)
                    put("resolvedFmGenre", state.resolvedFmGenre.name)
                    put("resolvedModalGenre", state.resolvedModalGenre.name)
                    put("resolvedChipGenre", state.resolvedChipGenre.name)
                    put("resolvedAdditiveGenre", state.resolvedAdditiveGenre.name)
                    put("resolvedChordGenre", state.resolvedChordGenre.name)
                    put("resolvedPercGenre", state.resolvedPercGenre.name)
                    put("resolvedSfxGenre", state.resolvedSfxGenre.name)
                    put("resolvedBentGenre", state.resolvedBentGenre.name)
                    put("resolvedHybridGenre", state.resolvedHybridGenre.name)
                    put("resolvedMembraneGenre", state.resolvedMembraneGenre.name)
                    put("resolvedBrassGenre", state.resolvedBrassGenre.name)
                    put("resolvedPluckGenre", state.resolvedPluckGenre.name)
                    put("resolvedClubStabGenre", state.resolvedClubStabGenre.name)
                    put("resolvedAfricanPercGenre", state.resolvedAfricanPercGenre.name)
                    put("resolvedAsianPercGenre", state.resolvedAsianPercGenre.name)
                    put("groovePreset", state.groovePreset.name)
                    state.grooveBpmOverride?.let { put("grooveBpmOverride", it) }
                    state.grooveSwingOverride?.let { put("grooveSwingOverride", it) }
                    state.customGrooveSteps?.let { steps ->
                        put("customGrooveSteps", JSONArray(steps.map { JSONArray(it) }))
                    }

                    put("drumPads", serializePads("drum", state.drumPads, nextPads, newFiles))
                    put("sub808Pads", serializePads("sub808", state.sub808Pads, nextPads, newFiles))
                    put("fmPads", serializePads("fm", state.fmPads, nextPads, newFiles))
                    put("modalPads", serializePads("modal", state.modalPads, nextPads, newFiles))
                    put("chipPads", serializePads("chip", state.chipPads, nextPads, newFiles))
                    put("additivePads", serializePads("additive", state.additivePads, nextPads, newFiles))
                    put("chordPads", serializePads("chord", state.chordPads, nextPads, newFiles))
                    put("percPads", serializePads("perc", state.percPads, nextPads, newFiles))
                    put("sfxPads", serializePads("sfx", state.sfxPads, nextPads, newFiles))
                    put("bentPads", serializePads("bent", state.bentPads, nextPads, newFiles))
                    put("hybridPads", serializePads("hybrid", state.hybridPads, nextPads, newFiles))
                    put("membranePads", serializePads("membrane", state.membranePads, nextPads, newFiles))
                    put("brassPads", serializePads("brass", state.brassPads, nextPads, newFiles))
                    put("pluckPads", serializePads("pluck", state.pluckPads, nextPads, newFiles))
                    put("clubStabPads", serializePads("clubStab", state.clubStabPads, nextPads, newFiles))
                    put("africanPercPads", serializePads("africanPerc", state.africanPercPads, nextPads, newFiles))
                    put("asianPercPads", serializePads("asianPerc", state.asianPercPads, nextPads, newFiles))
                    put("collectorBanksCount", state.collectorBanks.size)
                    put("activeCollectorBankIndex", state.activeCollectorBankIndex)
                    val collectorArr = JSONArray()
                    state.collectorBanks.forEachIndexed { bIdx, bank ->
                        collectorArr.put(serializePads("collector_$bIdx", bank, nextPads, newFiles, collector = true))
                    }
                    put("collectorBanks", collectorArr)
                }
                val tmp = File(filesDir, "sp404_ascii_state.json.tmp")
                tmp.writeText(root.toString(), Charsets.UTF_8)
                java.nio.file.Files.move(tmp.toPath(), stateFile.toPath(),
                    java.nio.file.StandardCopyOption.ATOMIC_MOVE,
                    java.nio.file.StandardCopyOption.REPLACE_EXISTING)
            }
            if (result.isSuccess) {
                savedPads.clear()
                savedPads.putAll(nextPads)
                val live = nextPads.values.flatMap { listOf(it.file, PcmStorageIo.stereoFile(it.file)) }.toSet()
                kitDir.listFiles()?.forEach { file ->
                    if (versionedPcm.matches(file.name) && file !in live) file.delete()
                }
            } else {
                newFiles.forEach { it.delete() }
            }
        }
    }

    private fun serializePads(
        prefix: String,
        pads: List<PadSlotUi>,
        nextPads: MutableMap<String, SavedPad>,
        newFiles: MutableList<File>,
        collector: Boolean = false
    ): JSONArray = JSONArray().apply {
        for (slot in pads) {
            val pad = slot.kitPad
            val empty = collector && pad.pcm.isEmpty()
            val metadata = JSONObject().apply {
                put("index", slot.index)
                put("name", if (empty) "---" else pad.name)
                put("muteGroup", if (empty) 0 else pad.muteGroup)
                put("isLocked", !empty && slot.isLocked)
                if (collector) put("empty", empty)
            }
            if (!empty) {
                val key = "${prefix}_${slot.index}"
                val cached = savedPads[key]
                val saved = if (cached != null && cached.mono === pad.pcm && cached.stereo === pad.stereoPcm) {
                    cached
                } else {
                    val mono = File(kitDir, "audio_${java.util.UUID.randomUUID()}.pcm")
                    val stereo = pad.stereoPcm
                    require(stereo == null || stereo.size.toLong() == pad.pcm.size * 2L)
                    newFiles.add(mono)
                    PcmStorageIo.writeShortArrayLE(mono, pad.pcm)
                    if (stereo != null) {
                        val stereoFile = PcmStorageIo.stereoFile(mono)
                        newFiles.add(stereoFile)
                        PcmStorageIo.writeShortArrayLE(stereoFile, stereo)
                    }
                    SavedPad(mono, pad.pcm, stereo)
                }
                nextPads[key] = saved
                metadata.put("audioFile", saved.file.name)
                PadPatchStorage.encode(pad)?.let { metadata.put("patch", it) }
            }
            put(metadata)
        }
    }

    private fun resolvePadAudio(metadata: JSONObject, legacyName: String): File {
        val name = metadata.optString("audioFile", legacyName)
        check(name == legacyName || (versionedPcm.matches(name) && !name.endsWith("_stereo.pcm")))
        return File(kitDir, name)
    }

    fun loadStartup(): Pair<RestoredAppSnapshot, JSONObject>? = synchronized(ioLock) {
        if (!stateFile.exists()) return null
        return runCatching {
            val json = JSONObject(stateFile.readText(Charsets.UTF_8))
            val drumGenre = enumOrDefault(
                json.optString("selectedDrumGenre").ifEmpty { json.optString("selectedGenre") },
                KitFlavor.TRAP_DRILL
            )
            val sub808Genre = enumOrDefault(json.optString("selected808Genre"), Sub808Genre.TRAP_DRILL)
            val fmGenre = enumOrDefault(json.optString("selectedFmGenre"), FmDrumGenre.DIGITONE_CLUB)
            val modalGenre = enumOrDefault(json.optString("selectedModalGenre"), ModalDrumGenre.AMAPIANO_LOG)
            val chipGenre = enumOrDefault(json.optString("selectedChipGenre"), ChipDrumGenre.GAMEBOY_DMG)
            val additiveGenre = enumOrDefault(json.optString("selectedAdditiveGenre"), AdditiveDrumGenre.CRYSTAL_GLASS)
            val chordGenre = enumOrDefault(json.optString("selectedChordGenre"), ChordStabGenre.LOFI_JAZZ_SP)
            val percGenre = enumOrDefault(json.optString("selectedPercGenre"), HandPercGenre.SALSA_CUBANA)
            val sfxGenre = enumOrDefault(json.optString("selectedSfxGenre"), DubSirenGenre.ROOTS_DUB_SIREN)
            val bentGenre = enumOrDefault(json.optString("selectedBentGenre"), CircuitBentGenre.SPEAK_BENT)
            val membraneGenre = enumOrDefault(json.optString("selectedMembraneGenre"), MembraneDrumGenre.TAIKO_CINEMA)
            val brassGenre = enumOrDefault(json.optString("selectedBrassGenre"), BrassHornGenre.TRAP_TUBA)
            val pluckGenre = enumOrDefault(json.optString("selectedPluckGenre"), SuperPluckGenre.PROG_HOUSE_PLK)
            val clubStabGenre = enumOrDefault(json.optString("selectedClubStabGenre"), ClubStabGenre.HOUSE_90S_M1)
            val africanPercGenre = enumOrDefault(json.optString("selectedAfricanPercGenre"), AfricanPercGenre.WEST_AFRICAN_MANDE)
            val asianPercGenre = enumOrDefault(json.optString("selectedAsianPercGenre"), AsianPercGenre.TAIKO_MATSURI)
            val hybridGenre = enumOrDefault(json.optString("selectedHybridGenre"), HybridKitGenre.TRAP_DRILL_HYBRID)
            val scale = enumOrDefault(json.optString("selectedScale"), MusicalScale.NATURAL_MINOR)
            val rootNote = json.optInt("rootNote", 36).coerceIn(36, 47)
            val drumSeedHex = json.optString("drumSeedHex").ifEmpty { json.optString("currentSeedHex", "0404") }
            val sub808SeedHex = json.optString("sub808SeedHex", "0808")
            val fmSeedHex = json.optString("fmSeedHex", "0F04")
            val modalSeedHex = json.optString("modalSeedHex", "0D04")
            val chipSeedHex = json.optString("chipSeedHex", "0C04")
            val additiveSeedHex = json.optString("additiveSeedHex", "0A04")
            val chordSeedHex = json.optString("chordSeedHex", "0C4D")
            val percSeedHex = json.optString("percSeedHex", "0E04")
            val sfxSeedHex = json.optString("sfxSeedHex", "0504")
            val bentSeedHex = json.optString("bentSeedHex", "0B97")
            val hybridSeedHex = json.optString("hybridSeedHex", "0704")
            val membraneSeedHex = json.optString("membraneSeedHex", "0D90")
            val brassSeedHex = json.optString("brassSeedHex", "0B85")
            val pluckSeedHex = json.optString("pluckSeedHex", "091C")
            val clubStabSeedHex = json.optString("clubStabSeedHex", "057B")
            val africanPercSeedHex = json.optString("africanPercSeedHex", "0AF8")
            val asianPercSeedHex = json.optString("asianPercSeedHex", "0A51")
            val exportTarget = enumOrDefault(json.optString("exportTarget"), UsbExportTarget.DIRECT_BANK)
            val busFxMode = enumOrDefault(json.optString("busFxMode"), BusFxRoutingMode.AUTO_MIX)
            val midiLiveTarget = enumOrDefault(json.optString("midiLiveTarget"), UsbMidiLiveTarget.OFF)
            val tailLimitMode = enumOrDefault(json.optString("tailLimitMode"), TailLimitMode.FULL)
            val dynamicsMode = enumOrDefault(json.optString("dynamicsMode"), KitDynamicsMode.HARD_127)
            val masterColorMode = enumOrDefault(json.optString("masterColorMode"), MasterColorMode.CLEAN)
            val orientationMode = enumOrDefault(json.optString("orientationMode"), ScreenOrientationMode.AUTO)
            val targetProject = json.optInt("targetProject", 1).coerceIn(1, 16)
            val keepLocks = json.optBoolean("keepLocksOnGenreChange", true)
            val autoRoll = json.optBoolean("autoRollOnGenreChange", true)
            val asciiTheme = enumOrDefault(json.optString("asciiTheme"), AsciiTheme.PRISM)
            val haptics = json.optBoolean("hapticsEnabled", true)

            val drumPads = deserializePads("drum", json.optJSONArray("drumPads") ?: json.optJSONArray("pads"))
            val snapshot = RestoredAppSnapshot(
                resolvedDrumGenre = runCatching { KitFlavor.valueOf(json.optString("resolvedDrumGenre")) }.getOrNull(),
                resolved808Genre = runCatching { Sub808Genre.valueOf(json.optString("resolved808Genre")) }.getOrNull(),
                resolvedFmGenre = runCatching { FmDrumGenre.valueOf(json.optString("resolvedFmGenre")) }.getOrNull(),
                resolvedModalGenre = runCatching { ModalDrumGenre.valueOf(json.optString("resolvedModalGenre")) }.getOrNull(),
                resolvedChipGenre = runCatching { ChipDrumGenre.valueOf(json.optString("resolvedChipGenre")) }.getOrNull(),
                resolvedAdditiveGenre = runCatching { AdditiveDrumGenre.valueOf(json.optString("resolvedAdditiveGenre")) }.getOrNull(),
                resolvedChordGenre = runCatching { ChordStabGenre.valueOf(json.optString("resolvedChordGenre")) }.getOrNull(),
                resolvedPercGenre = runCatching { HandPercGenre.valueOf(json.optString("resolvedPercGenre")) }.getOrNull(),
                resolvedSfxGenre = runCatching { DubSirenGenre.valueOf(json.optString("resolvedSfxGenre")) }.getOrNull(),
                resolvedBentGenre = runCatching { CircuitBentGenre.valueOf(json.optString("resolvedBentGenre")) }.getOrNull(),
                resolvedHybridGenre = runCatching { HybridKitGenre.valueOf(json.optString("resolvedHybridGenre")) }.getOrNull(),
                resolvedMembraneGenre = runCatching { MembraneDrumGenre.valueOf(json.optString("resolvedMembraneGenre")) }.getOrNull(),
                resolvedBrassGenre = runCatching { BrassHornGenre.valueOf(json.optString("resolvedBrassGenre")) }.getOrNull(),
                resolvedPluckGenre = runCatching { SuperPluckGenre.valueOf(json.optString("resolvedPluckGenre")) }.getOrNull(),
                resolvedClubStabGenre = runCatching { ClubStabGenre.valueOf(json.optString("resolvedClubStabGenre")) }.getOrNull(),
                resolvedAfricanPercGenre = runCatching { AfricanPercGenre.valueOf(json.optString("resolvedAfricanPercGenre")) }.getOrNull(),
                resolvedAsianPercGenre = runCatching { AsianPercGenre.valueOf(json.optString("resolvedAsianPercGenre")) }.getOrNull(),
                groovePreset = enumOrDefault(json.optString("groovePreset"), GroovePreset.AUTO),
                grooveBpmOverride = json.optInt("grooveBpmOverride").takeIf { it in 40..220 },
                grooveSwingOverride = json.optInt("grooveSwingOverride").takeIf { it in 50..68 },
                customGrooveSteps = decodeGrooveSteps(json.optJSONArray("customGrooveSteps")),
                selectedDrumGenre = drumGenre,
                selected808Genre = sub808Genre,
                selectedFmGenre = fmGenre,
                selectedModalGenre = modalGenre,
                selectedChipGenre = chipGenre,
                selectedAdditiveGenre = additiveGenre,
                selectedChordGenre = chordGenre,
                selectedPercGenre = percGenre,
                selectedSfxGenre = sfxGenre,
                selectedBentGenre = bentGenre,
                selectedMembraneGenre = membraneGenre,
                selectedBrassGenre = brassGenre,
                selectedPluckGenre = pluckGenre,
                selectedClubStabGenre = clubStabGenre,
                selectedAfricanPercGenre = africanPercGenre,
                selectedAsianPercGenre = asianPercGenre,
                selectedHybridGenre = hybridGenre,
                selectedScale = scale,
                rootNote = rootNote,
                drumSeedHex = drumSeedHex,
                sub808SeedHex = sub808SeedHex,
                fmSeedHex = fmSeedHex,
                modalSeedHex = modalSeedHex,
                chipSeedHex = chipSeedHex,
                additiveSeedHex = additiveSeedHex,
                chordSeedHex = chordSeedHex,
                percSeedHex = percSeedHex,
                sfxSeedHex = sfxSeedHex,
                bentSeedHex = bentSeedHex,
                hybridSeedHex = hybridSeedHex,
                membraneSeedHex = membraneSeedHex,
                brassSeedHex = brassSeedHex,
                pluckSeedHex = pluckSeedHex,
                clubStabSeedHex = clubStabSeedHex,
                africanPercSeedHex = africanPercSeedHex,
                asianPercSeedHex = asianPercSeedHex,
                exportTarget = exportTarget,
                busFxMode = busFxMode,
                midiLiveTarget = midiLiveTarget,
                tailLimitMode = tailLimitMode,
                dynamicsMode = dynamicsMode,
                masterColorMode = masterColorMode,
                orientationMode = orientationMode,
                targetProject = targetProject,
                keepLocksOnGenreChange = keepLocks,
                autoRollOnGenreChange = autoRoll,
                asciiTheme = asciiTheme,
                hapticsEnabled = haptics,
                drumPads = drumPads,
                sub808Pads = emptyList(),
                fmPads = emptyList(),
                modalPads = emptyList(),
                chipPads = emptyList(),
                additivePads = emptyList(),
                chordPads = emptyList(),
                percPads = emptyList(),
                sfxPads = emptyList(),
                bentPads = emptyList(),
                hybridPads = emptyList(),
                membranePads = emptyList(),
                brassPads = emptyList(),
                pluckPads = emptyList(),
                clubStabPads = emptyList(),
                africanPercPads = emptyList(),
                asianPercPads = emptyList(),
                collectorBanks = listOf(emptyCollectorBank()),
                activeCollectorBankIndex = 0
            )
            snapshot to json
        }.getOrNull()
    }

    fun loadDeferred(json: JSONObject): DeferredAppPads = synchronized(ioLock) {
        val collectorArr = json.optJSONArray("collectorBanks")
        val restoredCollectorBanks = if (collectorArr != null && collectorArr.length() > 0) {
            val out = mutableListOf<List<PadSlotUi>>()
            for (bIdx in 0 until collectorArr.length()) {
                val bank = deserializeCollectorBank(bIdx, collectorArr.optJSONArray(bIdx))
                if (bank.size == 16) out.add(bank)
            }
            out.ifEmpty { listOf(emptyCollectorBank()) }
        } else {
            listOf(emptyCollectorBank())
        }
        val activeCollectorBankIdx = json.optInt("activeCollectorBankIndex", 0)
            .coerceIn(0, (restoredCollectorBanks.size - 1).coerceAtLeast(0))

        DeferredAppPads(
            sub808Pads = deserializePads("sub808", json.optJSONArray("sub808Pads")),
            fmPads = deserializePads("fm", json.optJSONArray("fmPads")),
            modalPads = deserializePads("modal", json.optJSONArray("modalPads")),
            chipPads = deserializePads("chip", json.optJSONArray("chipPads")),
            additivePads = deserializePads("additive", json.optJSONArray("additivePads")),
            chordPads = deserializePads("chord", json.optJSONArray("chordPads")),
            percPads = deserializePads("perc", json.optJSONArray("percPads")),
            sfxPads = deserializePads("sfx", json.optJSONArray("sfxPads")),
            bentPads = deserializePads("bent", json.optJSONArray("bentPads")),
            hybridPads = deserializePads("hybrid", json.optJSONArray("hybridPads")),
            membranePads = deserializePads("membrane", json.optJSONArray("membranePads")),
            brassPads = deserializePads("brass", json.optJSONArray("brassPads")),
            pluckPads = deserializePads("pluck", json.optJSONArray("pluckPads")),
            clubStabPads = deserializePads("clubStab", json.optJSONArray("clubStabPads")),
            africanPercPads = deserializePads("africanPerc", json.optJSONArray("africanPercPads")),
            asianPercPads = deserializePads("asianPerc", json.optJSONArray("asianPercPads")),
            collectorBanks = restoredCollectorBanks,
            activeCollectorBankIndex = activeCollectorBankIdx
        )
    }

    fun load(): RestoredAppSnapshot? = synchronized(ioLock) {
        val (startup, json) = loadStartup() ?: return null
        val deferred = loadDeferred(json)
        return startup.copy(
            sub808Pads = deferred.sub808Pads,
            fmPads = deferred.fmPads,
            modalPads = deferred.modalPads,
            chipPads = deferred.chipPads,
            additivePads = deferred.additivePads,
            chordPads = deferred.chordPads,
            percPads = deferred.percPads,
            sfxPads = deferred.sfxPads,
            bentPads = deferred.bentPads,
            hybridPads = deferred.hybridPads,
            membranePads = deferred.membranePads,
            brassPads = deferred.brassPads,
            pluckPads = deferred.pluckPads,
            clubStabPads = deferred.clubStabPads,
            africanPercPads = deferred.africanPercPads,
            asianPercPads = deferred.asianPercPads,
            collectorBanks = deferred.collectorBanks,
            activeCollectorBankIndex = deferred.activeCollectorBankIndex
        )
    }

    private fun deserializeCollectorBank(bankIndex: Int, arr: JSONArray?): List<PadSlotUi> {
        if (arr == null || arr.length() != 16) return emptyList()
        val list = ArrayList<PadSlotUi>(16)
        for (i in 0 until 16) {
            val obj = arr.optJSONObject(i) ?: return emptyList()
            val idx = obj.optInt("index", i)
            if (idx !in 0..15) return emptyList()
            val isEmpty = obj.optBoolean("empty", false)
            if (isEmpty) {
                list.add(PadSlotUi(index = idx, kitPad = KitPad(idx, "---", ShortArray(0)), isLocked = false))
            } else {
                val fileName = "collector_%d_pad_%02d.pcm".format(Locale.ROOT, bankIndex, idx)
                val pcmFile = resolvePadAudio(obj, fileName)
                val pcm = PcmStorageIo.readShortArrayLE(pcmFile) ?: ShortArray(0)
                val pad = KitPad(
                    padIndex = idx,
                    name = if (pcm.isEmpty()) "---" else obj.optString("name", "PAD %02d".format(Locale.ROOT, idx + 1)),
                    pcm = pcm,
                    preserveRenderedAudio = true,
                    stereoPcm = PcmStorageIo.readStereo(pcmFile, pcm.size),
                    muteGroup = if (pcm.isEmpty()) 0 else obj.optInt("muteGroup", 0)
                )
                list.add(PadSlotUi(index = idx, kitPad = PadPatchStorage.restore(pad, obj.optString("patch")), isLocked = pcm.isNotEmpty() && obj.optBoolean("isLocked", false)))
            }
        }
        return list
    }

    private fun deserializePads(prefix: String, arr: JSONArray?): List<PadSlotUi> {
        if (arr == null || arr.length() != 16) return emptyList()
        val list = ArrayList<PadSlotUi>(16)
        for (i in 0 until 16) {
            val obj = arr.optJSONObject(i) ?: return emptyList()
            val idx = obj.optInt("index", i)
            if (idx !in 0..15) return emptyList()
            val fileName = "${prefix}_pad_%02d.pcm".format(Locale.ROOT, idx)
            val pcmFile = resolvePadAudio(obj, fileName)
            val pcm = if (pcmFile.exists() && pcmFile.length() == 0L) {
                ShortArray(0)
            } else {
                PcmStorageIo.readShortArrayLE(pcmFile) ?: return emptyList()
            }
            val pad = KitPad(
                padIndex = idx,
                name = obj.optString("name", "PAD %02d".format(Locale.ROOT, idx + 1)),
                pcm = pcm,
                preserveRenderedAudio = true,
                stereoPcm = PcmStorageIo.readStereo(pcmFile, pcm.size),
                muteGroup = obj.optInt("muteGroup", if (prefix == "sub808") ChokeGroups.BASS else 0)
            )
            list.add(PadSlotUi(index = idx, kitPad = PadPatchStorage.restore(pad, obj.optString("patch")), isLocked = obj.optBoolean("isLocked", false)))
        }
        return list
    }

    private fun decodeGrooveSteps(array: JSONArray?): List<List<Int>>? {
        if (array?.length() != 16) return null
        return List(16) { step ->
            val pads = array.optJSONArray(step) ?: return null
            (0 until pads.length()).map { pads.optInt(it, -1) }.filter { it in 0..15 }.distinct().sorted()
        }
    }

    private inline fun <reified T : Enum<T>> enumOrDefault(raw: String, fallback: T): T =
        runCatching { enumValueOf<T>(raw) }.getOrElse { fallback }
}
