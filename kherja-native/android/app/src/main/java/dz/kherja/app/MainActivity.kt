package dz.kherja.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.core.os.LocaleListCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import dz.kherja.app.data.api.AuthService
import dz.kherja.app.data.model.UserRole
import java.util.Locale
import kotlinx.coroutines.launch
import dz.kherja.app.ui.navigation.AppState
import dz.kherja.app.ui.navigation.DeepLink
import dz.kherja.app.ui.navigation.Routes
import dz.kherja.app.ui.screens.auth.AuthFlowScreen
import dz.kherja.app.ui.screens.driver.DriverDocumentsScreen
import dz.kherja.app.ui.screens.driver.DriverFlow
import dz.kherja.app.ui.screens.driver.DriverRegisterScreen
import dz.kherja.app.ui.screens.passenger.PassengerFlow
import dz.kherja.app.ui.shared.BubuCompanion
import dz.kherja.app.ui.screens.shared.SplashIntroScreen
import dz.kherja.app.ui.screens.shared.BubuChatScreen
import dz.kherja.app.ui.screens.shared.LegalScreen
import dz.kherja.app.ui.screens.shared.NotificationsScreen
import dz.kherja.app.ui.screens.shared.PaymentMethodsScreen
import dz.kherja.app.ui.screens.shared.SavedPlacesScreen
import dz.kherja.app.ui.screens.shared.SettingsScreen
import dz.kherja.app.ui.screens.shared.SupportScreen
import dz.kherja.app.ui.screens.shared.SyncListScreen
import dz.kherja.app.ui.theme.KherjaTheme
import dz.kherja.app.ui.viewmodel.AuthViewModel
import dz.kherja.app.ui.viewmodel.BubuChatViewModel
import dz.kherja.app.ui.viewmodel.DriverViewModel
import dz.kherja.app.ui.viewmodel.GoodsViewModel
import dz.kherja.app.ui.viewmodel.LegalViewModel
import dz.kherja.app.ui.viewmodel.NegotiationViewModel
import dz.kherja.app.ui.viewmodel.OfflineViewModel
import dz.kherja.app.ui.viewmodel.ParcelViewModel
import dz.kherja.app.ui.viewmodel.PassengerViewModel
import dz.kherja.app.ui.viewmodel.SavedPlacesViewModel
import dz.kherja.app.ui.viewmodel.SettingsViewModel
import java.util.Locale

/** Small factory helper so ViewModels can take constructor dependencies. */
fun <T : ViewModel> viewModelFactory(create: () -> T): ViewModelProvider.Factory =
    object : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <VM : ViewModel> create(modelClass: Class<VM>): VM = create() as VM
    }

/**
 * BUBU entry point (mirrors iOS KHERJAApp / RootView).
 * Flow: Auth → Passenger tabs / Driver tabs, with the small dismissible
 * BUBU companion overlaid bottom-end (never covering navigation/buttons).
 */
class MainActivity : ComponentActivity() {
    /**
     * Hoisted out of `setContent` so `onNewIntent` (a link opened while the
     * app is already running) can reach the same instance the UI observes.
     */
    private val appState = AppState()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // Deep link that launched the app (kherja://…): stored on AppState
        // and routed by RootScreen once the user is signed in.
        appState.handleDeepLink(intent?.data)
        val container = (application as KherjaApp).container
        setContent {
            KherjaTheme {
                val settingsVm: SettingsViewModel = viewModel(
                    factory = viewModelFactory { SettingsViewModel(applicationContext, container.settingsStore) }
                )
                val language by settingsVm.language.collectAsState()
                // Apply the chosen locale (AR = RTL) to the whole app via
                // AppCompatDelegate — the per-app locale API. This recreates
                // the activity with the new locale; the old
                // resources.updateConfiguration approach is deprecated and
                // does not survive process death.
                LaunchedEffect(language) {
                    AppCompatDelegate.setApplicationLocales(
                        LocaleListCompat.create(Locale.forLanguageTag(language.localeTag))
                    )
                }

                val authVm: AuthViewModel = viewModel(
                    factory = viewModelFactory {
                        AuthViewModel(container.authService, settingsVm.language)
                    }
                )
                val passengerVm: PassengerViewModel = viewModel(
                    factory = viewModelFactory { PassengerViewModel(container.rideRepository) }
                )
                val parcelVm: ParcelViewModel = viewModel(
                    factory = viewModelFactory { ParcelViewModel(container.parcelRepository) }
                )
                val driverVm: DriverViewModel = viewModel(
                    factory = viewModelFactory {
                        DriverViewModel(container.driverRepository, container.locationService)
                    }
                )
                val negotiationVm: NegotiationViewModel = viewModel(
                    factory = viewModelFactory { NegotiationViewModel(container.rideRepository) }
                )
                val goodsVm: GoodsViewModel = viewModel(
                    factory = viewModelFactory { GoodsViewModel(container.goodsRepository) }
                )
                val offlineVm: OfflineViewModel = viewModel(
                    factory = viewModelFactory { OfflineViewModel(container.rideRepository, container.database) }
                )
                val legalVm: LegalViewModel = viewModel(
                    factory = viewModelFactory { LegalViewModel(container.api, container.database) }
                )
                val savedPlacesVm: SavedPlacesViewModel = viewModel(
                    factory = viewModelFactory { SavedPlacesViewModel(container.api) }
                )
                val bubuChatVm: BubuChatViewModel = viewModel(
                    factory = viewModelFactory {
                        BubuChatViewModel(container.api, container.networkMonitor, settingsVm.language)
                    }
                )
                RootScreen(container.authService, appState, settingsVm, authVm, passengerVm, parcelVm, driverVm, negotiationVm, goodsVm, offlineVm, legalVm, savedPlacesVm, bubuChatVm)
            }
        }
    }

    /**
     * Deep link opened while the app is already running (singleTask /
     * singleTop delivery): same handling as the launch intent — the
     * RootScreen effect routes it (after sign-in when needed).
     */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        appState.handleDeepLink(intent.data)
    }
}

@Composable
private fun RootScreen(
    authService: AuthService,
    appState: AppState,
    settingsVm: SettingsViewModel,
    authVm: AuthViewModel,
    passengerVm: PassengerViewModel,
    parcelVm: ParcelViewModel,
    driverVm: DriverViewModel,
    negotiationVm: NegotiationViewModel,
    goodsVm: GoodsViewModel,
    offlineVm: OfflineViewModel,
    legalVm: LegalViewModel,
    savedPlacesVm: SavedPlacesViewModel,
    bubuChatVm: BubuChatViewModel
) {
    // Route every UI sign-out through AuthService.signOut() (server logout
    // with the refresh token + local token clear).
    val signOutScope = rememberCoroutineScope()
    LaunchedEffect(Unit) {
        appState.onSignOut = {
            signOutScope.launch { authService.signOut() }
        }
    }
    val navController = rememberNavController()
    val bubuEnabled by settingsVm.bubuEnabled.collectAsState()
    // Deep-link routing (Phase 5): while signed out the link stays pending
    // on AppState and this effect re-runs on sign-in. BUBU is routed here
    // (outer NavHost); ride/parcel links first navigate to the right home
    // and are consumed by the passenger/driver flow, which loads the
    // ride/parcel and opens its screen.
    val pendingLink = appState.pendingDeepLink
    LaunchedEffect(pendingLink, appState.isAuthenticated) {
        val link = pendingLink ?: return@LaunchedEffect
        if (!appState.isAuthenticated) return@LaunchedEffect
        when (link) {
            is DeepLink.Bubu -> {
                appState.consumeDeepLink()
                navController.navigate(Routes.BUBU_CHAT) { launchSingleTop = true }
            }
            is DeepLink.Ride, is DeepLink.Parcel -> {
                if (appState.role == UserRole.DRIVER) {
                    navController.navigate(Routes.DRIVER_DASHBOARD) { launchSingleTop = true }
                } else {
                    navController.navigate(Routes.PASSENGER_HOME) { launchSingleTop = true }
                }
                // Not consumed here: the flow below picks it up.
            }
        }
    }
    // Animated splash intro — shown once on cold start. rememberSaveable
    // keeps the dismissal across rotation; returning from background does
    // not recreate the activity, so the intro never replays on resume.
    var showIntro by rememberSaveable { mutableStateOf(true) }
    if (showIntro) {
        SplashIntroScreen(onFinished = { showIntro = false })
        return
    }
    Scaffold(
        floatingActionButton = {
            if (appState.showBubu && bubuEnabled && appState.isAuthenticated) {
                BubuCompanion(
                    settingsVm = settingsVm,
                    onDismiss = { appState.showBubu = false },
                    onChatClick = { navController.navigate(Routes.BUBU_CHAT) }
                )
            }
        }
    ) { padding ->
        Box(modifier = Modifier.padding(padding)) {
            NavHost(
                navController = navController,
                startDestination = Routes.AUTH_PHONE
            ) {
                composable(Routes.AUTH_PHONE) {
                    AuthFlowScreen(
                        appState = appState,
                        authVm = authVm,
                        navController = navController
                    )
                }
                composable(Routes.PASSENGER_HOME) {
                    PassengerFlow(
                        appState = appState,
                        passengerVm = passengerVm,
                        parcelVm = parcelVm,
                        negotiationVm = negotiationVm,
                        goodsVm = goodsVm,
                        offlineVm = offlineVm,
                        settingsVm = settingsVm,
                        bubuChatVm = bubuChatVm,
                        navController = navController
                    )
                }
                composable(Routes.DRIVER_DASHBOARD) {
                    DriverFlow(
                        appState = appState,
                        driverVm = driverVm,
                        settingsVm = settingsVm,
                        navController = navController
                    )
                }
                composable(Routes.DRIVER_REGISTER) {
                    DriverRegisterScreen(driverVm = driverVm, navController = navController)
                }
                composable(Routes.DRIVER_DOCUMENTS) {
                    DriverDocumentsScreen(driverVm = driverVm)
                }
                composable(Routes.SETTINGS) {
                    SettingsScreen(appState = appState, settingsVm = settingsVm, navController = navController)
                }
                composable(Routes.PRIVACY) {
                    val language by settingsVm.language.collectAsState()
                    LegalScreen(kind = "privacy", language = language, legalVm = legalVm)
                }
                composable(Routes.TERMS) {
                    val language by settingsVm.language.collectAsState()
                    LegalScreen(kind = "terms", language = language, legalVm = legalVm)
                }
                composable(Routes.SAVED_PLACES) {
                    SavedPlacesScreen(vm = savedPlacesVm)
                }
                composable(Routes.PAYMENT_METHODS) {
                    PaymentMethodsScreen()
                }
                composable(Routes.SYNC_LIST) { SyncListScreen() }
                composable(Routes.SUPPORT) { SupportScreen() }
                composable(Routes.NOTIFICATIONS) { NotificationsScreen(settingsVm) }
                composable(Routes.BUBU_CHAT) {
                    BubuChatScreen(
                        vm = bubuChatVm,
                        settingsVm = settingsVm,
                        onClose = { navController.popBackStack() }
                    )
                }
            }
        }
    }
}
