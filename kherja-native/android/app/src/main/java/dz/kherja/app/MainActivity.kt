package dz.kherja.app

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.unit.dp
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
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
import dz.kherja.app.ui.screens.driver.DriverInsuranceScreen
import dz.kherja.app.ui.screens.driver.DriverLicenceScreen
import dz.kherja.app.ui.screens.driver.DriverPendingScreen
import dz.kherja.app.ui.screens.driver.DriverRegisterScreen
import dz.kherja.app.ui.screens.driver.DriverRegistrationDocScreen
import dz.kherja.app.ui.screens.driver.DriverRoleScreen
import dz.kherja.app.ui.screens.passenger.MeshBleScreen
import dz.kherja.app.ui.screens.passenger.MeshContactsScreen
import dz.kherja.app.ui.screens.passenger.MeshDriverHubScreen
import dz.kherja.app.ui.screens.passenger.MeshOfferScreen
import dz.kherja.app.ui.screens.passenger.MeshPassengerHubScreen
import dz.kherja.app.ui.screens.passenger.MeshProgressScreen
import dz.kherja.app.ui.screens.passenger.MeshSosScreen
import dz.kherja.app.ui.screens.passenger.MeshTripScreen
import dz.kherja.app.ui.screens.passenger.PassengerFlow
import dz.kherja.app.ui.shared.BubuCompanion
import dz.kherja.app.ui.shared.DeleteAccountScreen
import dz.kherja.app.ui.screens.shared.BubuAiHomeScreen
import dz.kherja.app.ui.screens.shared.BubuDemandScreen
import dz.kherja.app.ui.screens.shared.BubuVoiceScreen
import dz.kherja.app.ui.screens.shared.OnboardingScreen
import dz.kherja.app.ui.screens.shared.SplashIntroScreen
import dz.kherja.app.ui.screens.shared.BubuChatScreen
import dz.kherja.app.ui.shared.LanguageScreen
import dz.kherja.app.ui.shared.LegalScreen
import dz.kherja.app.ui.shared.NotificationsScreen
import dz.kherja.app.ui.shared.PaymentMethodsScreen
import dz.kherja.app.ui.shared.SavedPlacesScreen
import dz.kherja.app.ui.shared.SettingsScreen
import dz.kherja.app.ui.shared.SupportScreen
import dz.kherja.app.ui.shared.SyncListScreen
import dz.kherja.app.ui.theme.KherjaTheme
import dz.kherja.app.ui.viewmodel.AuthViewModel
import dz.kherja.app.ui.viewmodel.BubuChatViewModel
import dz.kherja.app.ui.viewmodel.DriverViewModel
import dz.kherja.app.ui.viewmodel.FoodViewModel
import dz.kherja.app.ui.viewmodel.GoodsViewModel
import dz.kherja.app.ui.viewmodel.LegalViewModel
import dz.kherja.app.ui.viewmodel.NegotiationViewModel
import dz.kherja.app.ui.viewmodel.OfflineViewModel
import dz.kherja.app.ui.viewmodel.ParcelViewModel
import dz.kherja.app.ui.viewmodel.PassengerViewModel
import dz.kherja.app.ui.viewmodel.SavedPlacesViewModel
import dz.kherja.app.ui.viewmodel.SettingsViewModel

/** Small factory helper so ViewModels can take constructor dependencies. */
fun <T : ViewModel> viewModelFactory(create: () -> T): ViewModelProvider.Factory =
    object : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <VM : ViewModel> create(modelClass: Class<VM>): VM = create() as VM
    }

/**
 * BUBU entry point (mirrors iOS KHERJAApp / RootView).
 * Flow: splash intro → onboarding (first launch only) → Auth
 * (role choice → phone → OTP → profile) → Passenger tabs / Driver tabs,
 * with the small dismissible BUBU companion overlaid bottom-end (never
 * covering navigation/buttons).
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
                val foodVm: FoodViewModel = viewModel(
                    factory = viewModelFactory { FoodViewModel(container.api) }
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
                RootScreen(container.authService, appState, settingsVm, authVm, passengerVm, parcelVm, driverVm, negotiationVm, goodsVm, offlineVm, legalVm, savedPlacesVm, bubuChatVm, foodVm)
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
    bubuChatVm: BubuChatViewModel,
    foodVm: FoodViewModel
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
    // W-02 Onboarding — shown once after the splash on first launch
    // (flow: splash → onboarding → role choice → phone entry). The
    // "seen" flag lives in plain SharedPreferences so it survives
    // process death; finishing or skipping both mark it seen.
    val context = LocalContext.current
    val onboardingPrefs = remember {
        context.getSharedPreferences("bubu_prefs", Context.MODE_PRIVATE)
    }
    var showOnboarding by rememberSaveable {
        mutableStateOf(!onboardingPrefs.getBoolean("onboarding_seen", false))
    }
    if (showOnboarding) {
        val markSeenAndContinue = {
            onboardingPrefs.edit().putBoolean("onboarding_seen", true).apply()
            showOnboarding = false
        }
        OnboardingScreen(onFinished = markSeenAndContinue, onSkip = markSeenAndContinue)
        return
    }
    Scaffold(
        floatingActionButton = {
            if (appState.showBubu && bubuEnabled && appState.isAuthenticated) {
                // BUBU lives on the OUTER Scaffold while the bottom bar
                // lives on the INNER flow Scaffold: without this lift the
                // bubble floats over the "Profile" tab label. 88 dp clears
                // the nav-bar height + margin, so it always floats ABOVE
                // the bar, bottom-end, never covering a tab.
                Box(modifier = Modifier.padding(bottom = 88.dp)) {
                    BubuCompanion(
                        settingsVm = settingsVm,
                        onDismiss = { appState.showBubu = false },
                        onChatClick = { navController.navigate(Routes.BUBU_CHAT) }
                    )
                }
            }
        }
    ) { padding ->
        Box(modifier = Modifier.padding(padding)) {
            // Transitions: push screens slide + fade (250 ms); the two
            // top-level tab destinations switch instantly like iOS
            // TabView (no animation), which kills the "ghost text"
            // overlap. Reduced motion / animations disabled → no
            // animation anywhere (same rule BUBU already follows).
            val animationsAllowed = settingsVm.animationsAllowed
            val pushEnter: androidx.compose.animation.AnimatedContentTransitionScope<androidx.navigation.NavBackStackEntry>.() -> EnterTransition = {
                if (animationsAllowed) slideInHorizontally(
                    initialOffsetX = { it }, animationSpec = tween(250)
                ) + fadeIn(animationSpec = tween(250)) else EnterTransition.None
            }
            val pushExit: androidx.compose.animation.AnimatedContentTransitionScope<androidx.navigation.NavBackStackEntry>.() -> ExitTransition = {
                if (animationsAllowed) slideOutHorizontally(
                    targetOffsetX = { -it }, animationSpec = tween(250)
                ) + fadeOut(animationSpec = tween(250)) else ExitTransition.None
            }
            val pushPopEnter: androidx.compose.animation.AnimatedContentTransitionScope<androidx.navigation.NavBackStackEntry>.() -> EnterTransition = {
                if (animationsAllowed) slideInHorizontally(
                    initialOffsetX = { -it }, animationSpec = tween(250)
                ) + fadeIn(animationSpec = tween(250)) else EnterTransition.None
            }
            val pushPopExit: androidx.compose.animation.AnimatedContentTransitionScope<androidx.navigation.NavBackStackEntry>.() -> ExitTransition = {
                if (animationsAllowed) slideOutHorizontally(
                    targetOffsetX = { it }, animationSpec = tween(250)
                ) + fadeOut(animationSpec = tween(250)) else ExitTransition.None
            }
            val noTransitionEnter: androidx.compose.animation.AnimatedContentTransitionScope<androidx.navigation.NavBackStackEntry>.() -> EnterTransition =
                { EnterTransition.None }
            val noTransitionExit: androidx.compose.animation.AnimatedContentTransitionScope<androidx.navigation.NavBackStackEntry>.() -> ExitTransition =
                { ExitTransition.None }
            NavHost(
                navController = navController,
                startDestination = Routes.AUTH_PHONE,
                enterTransition = pushEnter,
                exitTransition = pushExit,
                popEnterTransition = pushPopEnter,
                popExitTransition = pushPopExit
            ) {
                composable(Routes.AUTH_PHONE) {
                    AuthFlowScreen(
                        appState = appState,
                        authVm = authVm,
                        navController = navController
                    )
                }
                composable(
                    Routes.PASSENGER_HOME,
                    enterTransition = noTransitionEnter,
                    exitTransition = noTransitionExit,
                    popEnterTransition = noTransitionEnter,
                    popExitTransition = noTransitionExit
                ) {
                    PassengerFlow(
                        appState = appState,
                        passengerVm = passengerVm,
                        parcelVm = parcelVm,
                        negotiationVm = negotiationVm,
                        goodsVm = goodsVm,
                        offlineVm = offlineVm,
                        settingsVm = settingsVm,
                        bubuChatVm = bubuChatVm,
                        foodVm = foodVm,
                        savedPlacesVm = savedPlacesVm,
                        navController = navController
                    )
                }
                composable(
                    Routes.DRIVER_DASHBOARD,
                    enterTransition = noTransitionEnter,
                    exitTransition = noTransitionExit,
                    popEnterTransition = noTransitionEnter,
                    popExitTransition = noTransitionExit
                ) {
                    DriverFlow(
                        appState = appState,
                        driverVm = driverVm,
                        settingsVm = settingsVm,
                        foodVm = foodVm,
                        navController = navController
                    )
                }
                composable(Routes.DRIVER_ROLE) {
                    DriverRoleScreen(vm = driverVm, navController = navController)
                }
                composable(Routes.DRIVER_REGISTER) {
                    DriverRegisterScreen(
                        vm = driverVm,
                        navController = navController,
                        userName = appState.currentUser?.fullName
                    )
                }
                composable(Routes.DRIVER_DOCUMENTS) {
                    DriverDocumentsScreen(vm = driverVm)
                }
                // Stitch D07–D09 + D15 (outer routes: reached from
                // registration, above the driver tab host).
                composable(Routes.DRIVER_DOC_LICENCE) {
                    DriverLicenceScreen(vm = driverVm, navController = navController)
                }
                composable(Routes.DRIVER_DOC_REGISTRATION) {
                    DriverRegistrationDocScreen(vm = driverVm, navController = navController)
                }
                composable(Routes.DRIVER_DOC_INSURANCE) {
                    DriverInsuranceScreen(vm = driverVm, navController = navController)
                }
                composable(Routes.DRIVER_PENDING) {
                    DriverPendingScreen(vm = driverVm, navController = navController)
                }
                composable(Routes.SETTINGS) {
                    SettingsScreen(appState = appState, settingsVm = settingsVm, navController = navController)
                }
                composable(Routes.LANGUAGE) {
                    LanguageScreen(settingsVm = settingsVm, navController = navController)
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
                    SavedPlacesScreen(vm = savedPlacesVm, navController = navController)
                }
                composable(Routes.DELETE_ACCOUNT) {
                    DeleteAccountScreen(
                        appState = appState,
                        navController = navController,
                        onDeleted = {
                            appState.signOut()
                            navController.navigate(Routes.AUTH_PHONE) {
                                popUpTo(Routes.AUTH_PHONE) { inclusive = true }
                            }
                        }
                    )
                }
                composable(Routes.PAYMENT_METHODS) {
                    PaymentMethodsScreen()
                }
                composable(Routes.SYNC_LIST) { SyncListScreen() }
                composable(Routes.SUPPORT) { SupportScreen(navController) }
                composable(Routes.NOTIFICATIONS) { NotificationsScreen(settingsVm) }
                composable(Routes.BUBU_CHAT) {
                    // AI02 "Confirm & Request" (and the AI03/AI04 "Book
                    // Manually" buttons) open the real booking flow:
                    // passenger home for riders, driver home for drivers.
                    // Nothing is ever booked from the chat itself.
                    val goToBookRide: () -> Unit = {
                        navController.navigate(
                            if (appState.role == UserRole.DRIVER) Routes.DRIVER_DASHBOARD
                            else Routes.PASSENGER_HOME
                        ) { launchSingleTop = true }
                    }
                    BubuChatScreen(
                        vm = bubuChatVm,
                        settingsVm = settingsVm,
                        onClose = { navController.popBackStack() },
                        onBookRide = goToBookRide,
                        onAiHomeClick = { navController.navigate(Routes.BUBU_AI_HOME) }
                    )
                }
                // Stitch BUBU AI home / demand / voice (AI01/AI03/AI04).
                composable(Routes.BUBU_AI_HOME) {
                    BubuAiHomeScreen(appState, bubuChatVm, navController)
                }
                composable(Routes.BUBU_AI_DEMAND) {
                    BubuDemandScreen(
                        navController = navController,
                        onBookRide = {
                            navController.navigate(
                                if (appState.role == UserRole.DRIVER) Routes.DRIVER_DASHBOARD
                                else Routes.PASSENGER_HOME
                            ) { launchSingleTop = true }
                        }
                    )
                }
                composable(Routes.BUBU_AI_VOICE) {
                    BubuVoiceScreen(
                        bubuChatVm = bubuChatVm,
                        settingsVm = settingsVm,
                        navController = navController,
                        onBookRide = {
                            navController.navigate(
                                if (appState.role == UserRole.DRIVER) Routes.DRIVER_DASHBOARD
                                else Routes.PASSENGER_HOME
                            ) { launchSingleTop = true }
                        }
                    )
                }
                // Stitch Offline Mesh (M01–M08).
                composable(Routes.MESH_PASSENGER) {
                    MeshPassengerHubScreen(offlineVm, navController)
                }
                composable(Routes.MESH_DRIVER) {
                    MeshDriverHubScreen(driverVm, navController)
                }
                composable(Routes.MESH_BLE) {
                    MeshBleScreen(navController)
                }
                composable(Routes.MESH_PROGRESS) {
                    MeshProgressScreen(offlineVm, navController)
                }
                composable(Routes.MESH_OFFER) {
                    MeshOfferScreen(navController)
                }
                composable(Routes.MESH_TRIP) {
                    MeshTripScreen(offlineVm, navController)
                }
                composable(Routes.MESH_SOS) {
                    MeshSosScreen(navController)
                }
                composable(Routes.MESH_CONTACTS) {
                    MeshContactsScreen()
                }
            }
        }
    }
}
