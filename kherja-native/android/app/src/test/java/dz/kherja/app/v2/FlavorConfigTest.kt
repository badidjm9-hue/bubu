package dz.kherja.app.v2

import dz.kherja.app.AppFlavor
import dz.kherja.app.BuildConfig
import dz.kherja.app.data.model.UserRole
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * One app, two sides. The API base URL comes from the Gradle property (kherja.api.base.url / .release) and every unit-test
 * task receives it as `bubu.expectedDebugBaseUrl`; the build must equal it.
 */
class FlavorConfigTest {
    @Test fun baseUrlComesFromTheSharedProperty() {
        val expected = System.getProperty("bubu.expectedDebugBaseUrl")
        assertTrue("Gradle must pass bubu.expectedDebugBaseUrl to unit tests", !expected.isNullOrBlank())
        assertEquals(expected, BuildConfig.KHERJA_API_BASE_URL)
    }

    @Test fun theUnifiedAppKeepsTheHistoricalIdAndVersion() {
        assertEquals("dz.bubu.passenger", BuildConfig.APPLICATION_ID)
        assertEquals(16, BuildConfig.VERSION_CODE)
        assertEquals("1.3.0-beta1", BuildConfig.VERSION_NAME)
    }

    @Test fun everyAccountBelongsInTheOneApp() {
        assertTrue(AppFlavor.accepts(UserRole.RIDER)); assertTrue(AppFlavor.accepts(UserRole.DRIVER))
        assertFalse(AppFlavor.hasDriverProfile(UserRole.RIDER)); assertTrue(AppFlavor.hasDriverProfile(UserRole.DRIVER))
    }

    @Test fun theHeaderNamesTheSideTheUserIsOn() {
        // Not signed in, nothing remembered: the passenger side.
        assertEquals("passenger", AppFlavor.HEADER_VALUE)
        assertFalse(AppFlavor.driverMode)
    }
}
