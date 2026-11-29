package dz.kherja.app

import dz.kherja.app.data.sync.offlineBackoffDelaySeconds
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Pure-JVM unit tests for the offline sync backoff (Phase 2).
 * Runs with `./gradlew testDebugUnitTest` — no Android SDK needed.
 * (NOT run on the Linux VM used for this phase: it has no Java/Gradle.)
 */
class SyncBackoffTest {

    @Test
    fun `backoff doubles from 2s and caps at 60s`() {
        assertEquals(2L, offlineBackoffDelaySeconds(1))
        assertEquals(4L, offlineBackoffDelaySeconds(2))
        assertEquals(8L, offlineBackoffDelaySeconds(3))
        assertEquals(16L, offlineBackoffDelaySeconds(4))
        assertEquals(32L, offlineBackoffDelaySeconds(5))
        assertEquals(60L, offlineBackoffDelaySeconds(6))
        assertEquals(60L, offlineBackoffDelaySeconds(10))
    }

    @Test
    fun `backoff never goes below 2s`() {
        assertEquals(2L, offlineBackoffDelaySeconds(0))
        assertEquals(2L, offlineBackoffDelaySeconds(-3))
    }
}
