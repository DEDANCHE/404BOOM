package com.dedanche.sp404companion.core.storage

import com.dedanche.sp404companion.core.audio.MusicalScale
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

data class VaultKitSaveRequest(
    val name: String,
    val engineTag: String,
    val genreShort: String,
    val genreEnumName: String,
    val seedHex: String,
    val rootNote: Int,
    val scale: MusicalScale,
    val suggestedBpm: Int,
    val shareCode: String,
    val pads: List<PadSlotData>,
    val tags: List<String>
)

data class VaultSaveResult(
    val savedKit: SavedUserKit?,
    val kits: List<SavedUserKit>
)

data class FavoriteToggleResult(
    val updatedKit: SavedUserKit?,
    val kits: List<SavedUserKit>,
    val error: Throwable?
)

internal class VaultCoordinator(
    private val storage: PresetVaultStorage,
    private val mutationMutex: Mutex
) {
    suspend fun toggleFavorite(
        kitId: String,
        publish: (FavoriteToggleResult) -> Unit = {}
    ): FavoriteToggleResult = mutationMutex.withLock {
        val result = runCatching { storage.toggleFavorite(kitId) }
        val outcome = FavoriteToggleResult(
            updatedKit = result.getOrNull(),
            kits = storage.listKits(),
            error = result.exceptionOrNull()
        )
        publish(outcome)
        outcome
    }

    suspend fun saveKit(
        request: VaultKitSaveRequest,
        publish: (VaultSaveResult) -> Unit = {}
    ): VaultSaveResult = mutationMutex.withLock {
        val result = VaultSaveResult(storage.saveKit(request), storage.listKits())
        publish(result)
        result
    }
}

internal fun PresetVaultStorage.saveKit(request: VaultKitSaveRequest): SavedUserKit? =
    saveKit(
        name = request.name,
        engineTag = request.engineTag,
        genreShort = request.genreShort,
        genreEnumName = request.genreEnumName,
        seedHex = request.seedHex,
        rootNote = request.rootNote,
        scale = request.scale,
        suggestedBpm = request.suggestedBpm,
        shareCode = request.shareCode,
        pads = request.pads,
        tags = request.tags
    )
