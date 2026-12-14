package dz.kherja.app.v2

import dz.kherja.app.AppFlavor
import dz.kherja.app.BuildConfig
import dz.kherja.app.data.model.UserRole
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Runs in BOTH flavors (testPassengerDebugUnitTest + testDriverDebugUnitTest). Owner safeguard: both apps read the
 * API base URL from the SAME Gradle property (kherja.api.base.url / .release) — Gradle passes that one value to every
 * unit-test task as `bubu.expectedDebugBaseUrl`, and each flavor's BuildConfig must equal it.
 */
class FlavorConfigTest {
    @Test fun baseUrlComesFromTheSharedProperty() {
        val expected = System.getProperty("bubu.expectedDebugBaseUrl")
        assertTrue("Gradle must pass bubu.expectedDebugBaseUrl to unit tests", !expected.isNullOrBlank())
        assertEquals(expected, BuildConfig.KHERJA_API_BASE_URL)
    }

    @Test fun flavorIdentityIsConsistent() {
        assertEquals(BuildConfig.APP_ROLE == "driver", AppFlavor.IS_DRIVER_APP)
        assertEquals(if (AppFlavor.IS_DRIVER_APP) "dz.bubu.driver" else "dz.bubu.passenger", BuildConfig.APPLICATION_ID)
        assertEquals(if (AppFlavor.IS_DRIVER_APP) "dz.bubu.passenger" else "dz.bubu.driver", AppFlavor.OTHER_APP_ID)
        assertNotEquals(BuildConfig.APPLICATION_ID, AppFlavor.OTHER_APP_ID)
        assertEquals(AppFlavor.ROLE, AppFlavor.HEADER_VALUE) // X-Bubu-App: passenger | driver
        assertEquals(12, BuildConfig.VERSION_CODE)
        assertEquals("1.1.0-beta10b", BuildConfig.VERSION_NAME)
    }

    @Test fun eachAppAcceptsOnlyItsRole() {
        if (AppFlavor.IS_DRIVER_APP) {
            assertTrue(AppFlavor.accepts(UserRole.DRIVER)); assertFalse(AppFlavor.accepts(UserRole.RIDER))
        } else {
            assertTrue(AppFlavor.accepts(UserRole.RIDER)); assertFalse(AppFlavor.accepts(UserRole.DRIVER))
        }
    }
}
