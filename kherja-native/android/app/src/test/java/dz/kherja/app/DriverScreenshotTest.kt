package dz.kherja.app

import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.runtime.CompositionLocalProvider
import androidx.core.app.ActivityOptionsCompat
import androidx.navigation.compose.rememberNavController
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import dz.kherja.app.ui.navigation.AppState
import dz.kherja.app.ui.screens.driver.DriverActiveTripScreen
import dz.kherja.app.ui.screens.driver.DriverDashboardScreen
import dz.kherja.app.ui.screens.driver.DriverDocumentsScreen
import dz.kherja.app.ui.screens.driver.DriverEarningsScreen
import dz.kherja.app.ui.screens.driver.DriverProfileScreen
import dz.kherja.app.ui.screens.driver.DriverRegisterScreen
import dz.kherja.app.ui.screens.driver.DriverRoleScreen
import dz.kherja.app.ui.screens.driver.DriverRequestsScreen
import dz.kherja.app.ui.theme.KherjaTheme
import dz.kherja.app.ui.viewmodel.DriverViewModel
import org.junit.Rule
import org.junit.Test

/**
 * Paparazzi screenshot tests — driver screens.
 * Same rules as PassengerScreenshotTest (see its header): static fake
 * data seeded synchronously before the snapshot, KherjaTheme wrapper,
 * virtual time 0.
 *
 * Not covered here (see the parent report): D-06 Wallet has no separate
 * native screen (earnings covers it); D-11 Offline queue has no separate
 * driver screen (the offline request screen is passenger-side).
 */
class DriverScreenshotTest {

    @get:Rule
    val paparazzi = Paparazzi(
        deviceConfig = DeviceConfig.PIXEL_5,
        theme = "android:Theme.Material.Light.NoActionBar"
    )

    private fun driverVm() = DriverViewModel(ScreenshotFakes.mockDriverRepository())

    /**
     * Paparazzi has no Activity, so a screen using
     * rememberLauncherForActivityResult crashes at composition
     * (IllegalStateException: no ActivityResultRegistryOwner). The
     * dashboard and documents screens request permissions / pick files,
     * so their snapshots run with this no-op registry instead. Launches
     * are no-ops in screenshots: no permission dialog can be shown.
     */
    private val fakeActivityResultRegistryOwner = object : ActivityResultRegistryOwner {
        override val activityResultRegistry: ActivityResultRegistry =
            object : ActivityResultRegistry() {
                override fun <I, O> onLaunch(
                    requestCode: Int,
                    contract: ActivityResultContract<I, O>,
                    input: I,
                    options: ActivityOptionsCompat?
                ) {
                    // No-op in screenshots.
                }
            }
    }

    private fun signedInAsAhmed() = AppState().also { it.signIn(ScreenshotFakes.ahmedUser) }

    /** D-01 Driver home — online toggle, greeting, earnings summary. */
    @Test
    fun d01_driver_dashboard() {
        val appState = signedInAsAhmed()
        val vm = driverVm()
        paparazzi.snapshot {
            KherjaTheme(darkTheme = false) {
                CompositionLocalProvider(
                    LocalActivityResultRegistryOwner provides fakeActivityResultRegistryOwner
                ) {
                    DriverDashboardScreen(appState, vm, rememberNavController())
                }
            }
        }
    }

    /**
     * D-02 Requests — approval lock by default: the ViewModel starts
     * PENDING_DOCUMENTS, so the screen shows the "upload documents"
     * lock, not the request list (a driver must never be offered a
     * ride they cannot take). The list itself renders once approved.
     */
    @Test
    fun d02_driver_requests() {
        val vm = driverVm()
        paparazzi.snapshot {
            KherjaTheme(darkTheme = false) { DriverRequestsScreen(vm, rememberNavController()) }
        }
    }

    /** Board Row 3 "Become a driver — Choose your role". */
    @Test
    fun driver_role() {
        val vm = driverVm()
        paparazzi.snapshot {
            KherjaTheme(darkTheme = false) { DriverRoleScreen(vm, rememberNavController()) }
        }
    }

    /**
     * D-03 Active trip — default state (no active trip).
     * There is no synchronous setter for the active trip, so the
     * populated trip state is not covered here.
     */
    @Test
    fun d03_driver_active_trip() {
        val vm = driverVm()
        paparazzi.snapshot {
            KherjaTheme(darkTheme = false) { DriverActiveTripScreen(vm) }
        }
    }

    /** D-04 Earnings — week summary (24,800 DA gross, 31 trips). */
    @Test
    fun d04_driver_earnings() {
        val vm = driverVm()
        paparazzi.snapshot {
            KherjaTheme(darkTheme = false) { DriverEarningsScreen(vm) }
        }
    }

    /** D-05/D-08 Driver profile (signed in as Ahmed B.). */
    @Test
    fun d05_driver_profile() {
        val appState = signedInAsAhmed()
        val vm = driverVm()
        paparazzi.snapshot {
            KherjaTheme(darkTheme = false) {
                DriverProfileScreen(appState, vm, rememberNavController())
            }
        }
    }

    /** D-09 Become a driver — registration form. */
    @Test
    fun d09_driver_register() {
        val vm = driverVm()
        paparazzi.snapshot {
            KherjaTheme(darkTheme = false) {
                DriverRegisterScreen(vm, rememberNavController())
            }
        }
    }

    /** Driver documents — empty list (no documents uploaded yet). */
    @Test
    fun driver_documents() {
        val vm = driverVm()
        paparazzi.snapshot {
            KherjaTheme(darkTheme = false) {
                CompositionLocalProvider(
                    LocalActivityResultRegistryOwner provides fakeActivityResultRegistryOwner
                ) {
                    DriverDocumentsScreen(vm)
                }
            }
        }
    }
}
