package com.dedanche.sp404companion.ui.viewmodel

import com.dedanche.sp404companion.core.storage.KitSaveRequest
import com.dedanche.sp404companion.core.storage.LocalKitStorage
import com.dedanche.sp404companion.core.storage.RestoredAppSnapshot
import org.json.JSONObject
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull

class SessionPersistenceCoordinator(
    private val save: (KitSaveRequest) -> Boolean,
    private val hasRecoveryArchive: () -> Boolean,
    private val saveRequest: () -> KitSaveRequest,
    private val loadStartup: () -> Pair<RestoredAppSnapshot, JSONObject>?,
    private val loadDeferred: (JSONObject) -> LocalKitStorage.DeferredAppPads,
    private val startupRestore: () -> Job?,
    private val deferredRestore: () -> Job?
) {
    constructor(
        storage: LocalKitStorage,
        saveRequest: () -> KitSaveRequest,
        startupRestore: () -> Job?,
        deferredRestore: () -> Job?
    ) : this(
        save = storage::save,
        hasRecoveryArchive = storage::hasSessionRecoveryArchive,
        saveRequest = saveRequest,
        loadStartup = storage::loadStartup,
        loadDeferred = storage::loadDeferred,
        startupRestore = startupRestore,
        deferredRestore = deferredRestore
    )

    companion object {
        @Volatile private var closingWriter: Job? = null
    }

    val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    val closing = CompletableDeferred<Unit>()
    private val requests = Channel<Unit>(Channel.CONFLATED)
    val lock = Mutex()
    private val saveFailedState = MutableStateFlow(false)
    val saveFailed = saveFailedState.asStateFlow()
    private val recoveryArchivedState = MutableStateFlow(false)
    val recoveryArchived = recoveryArchivedState.asStateFlow()

    val previousWriter: Job? = closingWriter
    val writer: Job = run {
        ioScope.launch {
            previousWriter?.join()
            while (requests.receiveCatching().isSuccess) {
                withTimeoutOrNull(80L) { closing.await() }
                if (!awaitRestoration()) {
                    saveFailedState.value = true
                    continue
                }
                var retryDelay = 1_000L
                while (true) {
                    val isClosing = closing.isCompleted
                    val saved = try {
                        lock.withLock {
                            requests.tryReceive()
                            saveNow(saveRequest())
                        }
                    } catch (cancelled: kotlinx.coroutines.CancellationException) {
                        throw cancelled
                    } catch (_: Exception) {
                        // A failed snapshot must not permanently stop the single writer.
                        saveFailedState.value = true
                        false
                    }
                    if (saved || isClosing) break
                    withTimeoutOrNull(retryDelay) { closing.await() }
                    retryDelay = (retryDelay * 2).coerceAtMost(8_000L)
                }
            }
        }.also { job ->
            job.invokeOnCompletion {
                if (closingWriter === job) closingWriter = null
            }
        }
    }

    suspend fun awaitRestoration(): Boolean {
        val startup = startupRestore()
        startup?.join()
        if (startup?.isCancelled == true) return false
        // Startup creates the deferred job, so resolve it only after startup completes.
        val deferred = deferredRestore()
        deferred?.join()
        return deferred?.isCancelled != true
    }

    fun requestPersist() {
        requests.trySend(Unit)
    }

    fun loadStartupSnapshot(): Pair<RestoredAppSnapshot, JSONObject>? = loadStartup()

    fun loadDeferredSnapshot(manifest: JSONObject): LocalKitStorage.DeferredAppPads =
        loadDeferred(manifest)

    fun saveNow(request: KitSaveRequest): Boolean =
        save(request).also {
            saveFailedState.value = !it
            recoveryArchivedState.value = hasRecoveryArchive()
        }

    fun saveForExport(request: KitSaveRequest): Boolean =
        saveNow(request).also { if (!it) requestPersist() }

    fun refreshRecoveryArchived() {
        recoveryArchivedState.value = hasRecoveryArchive()
    }

    fun close() {
        val job = writer
        if (!job.isCompleted) {
            closingWriter = job
            job.invokeOnCompletion {
                if (closingWriter === job) closingWriter = null
            }
        }
        requests.close()
        closing.complete(Unit)
    }
}
