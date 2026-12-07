package com.dedanche.sp404companion.core.storage

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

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
}
