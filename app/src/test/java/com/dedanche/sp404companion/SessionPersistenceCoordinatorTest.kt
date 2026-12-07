package com.dedanche.sp404companion

import com.dedanche.sp404companion.ui.viewmodel.GeneratorUiState
import com.dedanche.sp404companion.ui.viewmodel.SessionPersistenceCoordinator
import com.dedanche.sp404companion.ui.viewmodel.toKitSaveRequest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.atomic.AtomicInteger

class SessionPersistenceCoordinatorTest {
    @Test fun conflatesRequestsAndRetriesBeforeClosing() = runBlocking {
        val attempts = AtomicInteger()
        val coordinator = SessionPersistenceCoordinator(
            save = {
                if (attempts.incrementAndGet() > 1) {
                    true
                } else {
                    false
                }
            },
            hasRecoveryArchive = { attempts.get() > 0 },
            saveRequest = { GeneratorUiState().toKitSaveRequest() },
            loadStartup = { null },
            loadDeferred = { error("Deferred restore is not exercised by this test") },
            startupRestore = { null },
            deferredRestore = { null }
        )

        repeat(8) { coordinator.requestPersist() }
        withTimeout(4_000) {
            coordinator.saveFailed.first { it }
            coordinator.saveFailed.first { !it }
        }
        assertEquals(2, attempts.get())
        assertFalse(coordinator.saveFailed.value)
        assertTrue(coordinator.recoveryArchived.value)

        coordinator.close()
        coordinator.writer.join()
    }
}
