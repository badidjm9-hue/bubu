package dz.kherja.app.ui.screens.driver

import androidx.compose.runtime.Composable
import androidx.navigation.NavController
import dz.kherja.app.ui.navigation.AppState
import dz.kherja.app.ui.screens.driver.glass.DriverDocumentsScreenGlass
import dz.kherja.app.ui.screens.driver.glass.DriverGlassFlow
import dz.kherja.app.ui.screens.driver.glass.DriverRegisterScreenGlass
import dz.kherja.app.ui.screens.driver.glass.DriverRoleScreenGlass
import dz.kherja.app.ui.viewmodel.DriverViewModel
import dz.kherja.app.ui.viewmodel.FoodViewModel
import dz.kherja.app.ui.viewmodel.SettingsViewModel

/*
 * Entry points of the driver app used by the outer NavHost (MainActivity). Every body lives in ui/screens/driver/glass (package)
 * (the Aqua glass library). The board-style screens that used to live in this file (dashboard, requests, active trip,
 * earnings, profile, role, registration, documents — ~1,400 lines) were deleted: nothing could reach them any more.
 */

/** Home · My Trips · Earnings · Profile and every driver screen behind them. */
@Composable
fun DriverFlow(
    appState: AppState,
    driverVm: DriverViewModel,
    settingsVm: SettingsViewModel,
    @Suppress("UNUSED_PARAMETER") foodVm: FoodViewModel? = null,
    navController: NavController
) = DriverGlassFlow(appState, driverVm, settingsVm, navController)

/** Welcome / role (after sign-in). Skips itself for an account that already has a driver profile. */
@Composable
fun DriverRoleScreen(vm: DriverViewModel, navController: NavController) = DriverRoleScreenGlass(vm, navController)

/** Vehicle registration (POST /drivers/register). */
@Composable
fun DriverRegisterScreen(vm: DriverViewModel, navController: NavController, @Suppress("UNUSED_PARAMETER") userName: String? = null) = dz.kherja.app.ui.screens.driver.stage.VehicleWizardScreen(vm, navController)

/** Access-to-requests set-up (after verification and from the profile). */
@Composable
fun DriverAccessScreen(navController: NavController) = dz.kherja.app.ui.screens.driver.stage.AccessSetupScreen(
    onDone = { navController.navigate(dz.kherja.app.ui.navigation.Routes.DRIVER_DASHBOARD) { popUpTo(0) { inclusive = true } } }, onBack = { if (!navController.popBackStack()) navController.navigate(dz.kherja.app.ui.navigation.Routes.DRIVER_DASHBOARD) },
)

/** Documents hub: upload, review status, approval. */
@Composable
fun DriverDocumentsScreen(vm: DriverViewModel, navController: NavController? = null) = DriverDocumentsScreenGlass(vm, navController)
