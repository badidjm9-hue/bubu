package dz.kherja.app

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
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
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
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
import dz.kherja.app.ui.screens.driver.DriverDocumentsScreen
import dz.kherja.app.ui.screens.driver.DriverFlow
import dz.kherja.app.ui.screens.driver.DriverRegisterScreen
import dz.kherja.app.ui.screens.driver.DriverRoleScreen
import dz.kherja.app.ui.screens.passenger.PassengerFlow
import dz.kherja.app.ui.screens.shared.BubuIntroFlow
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
class MainActivity : AppCompatActivity() {
    /**
     * Hoisted out of `setContent` so `onNewIntent` (a link opened while the
     * app is already running) can reach the same instance the UI observes.
     */
    private val appState = AppState()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        CrashReporter.showPending(this)
        enableEdgeToEdge()
        // Deep link that launched the app (kherja://…): stored on AppState
        // and routed by RootScreen once the user is signed in.
        appState.handleDeepLink(intent?.data)
        val container = (application as KherjaApp).container
        // Language: AppCompat applies + persists the per-app locale before the first frame. Installs that stored a
        // language in DataStore before per-app locales existed are migrated once (tiny read, only while no locale is set).
        if (!dz.kherja.app.i18n.AppLocale.isExplicit()) {
            val saved = kotlinx.coroutines.runBlocking { runCatching { container.settingsStore.loadLanguageCode() }.getOrNull() }
            dz.kherja.app.i18n.AppLocale.bootstrapFromSaved(saved)
        }
        setContent {
            KherjaTheme {
                val settingsVm: SettingsViewModel = viewModel(
                    factory = viewModelFactory { SettingsViewModel(applicationContext, container.settingsStore) }
                )
                // The language is applied by SettingsViewModel.setLanguage → AppLocale (AppCompatDelegate per-app locale):
                // the activity is re-created with the new strings / fonts / RTL. Nothing re-applies it here (the old
                // LaunchedEffect forced a stale default on every start).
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
                // Reduce Motion = system "Remove animations" OR the in-app BUBU animations toggle (Settings).
                val inAppMotionOff by settingsVm.bubuAnimationsDisabled.collectAsState()
                val reduceMotion = inAppMotionOff || dz.kherja.app.ui.glass.motion.systemReduceMotion(applicationContext)
                Box {
                dz.kherja.app.ui.glass.motion.ProvideBubuMotion(reduceMotion) {
                    RootScreen(container, appState, settingsVm, authVm, passengerVm, parcelVm, driverVm, negotiationVm, goodsVm, offlineVm, legalVm, savedPlacesVm, bubuChatVm, foodVm)
                }
                dz.kherja.app.ui.screens.shared.SplashWipeHost()
                }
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
    container: AppContainer,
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
    val authService: AuthService = container.authService
    val signOutScope = rememberCoroutineScope()
    // Scopes the device-key registration (offline PIN signatures) to the signed-in user.
    LaunchedEffect(appState.currentUser?.id) { container.signedInUserId = appState.currentUser?.id }
    LaunchedEffect(Unit) {
        appState.onSignOut = {
            signOutScope.launch { authService.signOut() }
        }
    }
    val navController = rememberNavController()
    // The button that moves the account between the passenger side and the driver side (ui/glass/ModeSwitch.kt).
    val modeContext = LocalContext.current
    val modeRole = appState.role
    androidx.compose.runtime.SideEffect {
        dz.kherja.app.ui.glass.ModeSwitchState.spec = dz.kherja.app.ui.glass.ModeSwitchSpec(dz.kherja.app.AppFlavor.hasDriverProfile(modeRole)) { toDriver ->
            dz.kherja.app.AppFlavor.setDriverMode(modeContext, toDriver)
            // DRIVER_ROLE decides between registration, documents and the dashboard from the real driver profile.
            runCatching { navController.navigate(if (toDriver) Routes.DRIVER_ROLE else Routes.PASSENGER_HOME) { popUpTo(0) { inclusive = true } } }
        }
    }
    // Cold start: the tokens survive the app being closed, so restore the session instead of showing the sign-in again.
    var restoredUser by remember { mutableStateOf<dz.kherja.app.data.model.User?>(null) }
    LaunchedEffect(Unit) {
        if (appState.isAuthenticated) return@LaunchedEffect
        val u = authService.restoreSession() ?: return@LaunchedEffect
        appState.signIn(u)
        restoredUser = u
        // Re-check with the server in the background: the session ends only if the server really ended it.
        if (!authService.sessionStillValid()) {
            restoredUser = null
            appState.signOut()
            runCatching { navController.navigate(Routes.AUTH_PHONE) { popUpTo(navController.graph.id) { inclusive = true } } }
        }
    }
    LaunchedEffect(appState.currentUser) { appState.currentUser?.let { authService.rememberUser(it) } }
    val bubuEnabled by settingsVm.bubuEnabled.collectAsState()
    // Backend capabilities (GET /config/capabilities): a feature reported unavailable is not offered at all (no dead entry points).
    val caps by container.capabilities.capabilities.collectAsState()
    LaunchedEffect(Unit) { container.capabilities.refresh() }
    val bubuAiAvailable = !dz.kherja.app.AppFlavor.IS_DRIVER_APP && caps.isEnabled(dz.kherja.app.data.api.Capabilities.BUBU_AI) // strict: only an explicit bubu_ai=true; the driver app has no chat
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
                // The passenger flow opens the chat (consumes the link) when bubu_ai is on; otherwise the link is dropped.
                if (bubuAiAvailable) navController.navigate(Routes.PASSENGER_HOME) { launchSingleTop = true } else appState.consumeDeepLink()
            }
            is DeepLink.Commission -> {
                if (appState.role == UserRole.DRIVER && dz.kherja.app.AppFlavor.accepts(appState.role)) navController.navigate(Routes.DRIVER_DASHBOARD) { launchSingleTop = true } else appState.consumeDeepLink()
            }
            is DeepLink.Ride, is DeepLink.Parcel -> {
                if (dz.kherja.app.AppFlavor.driverMode && dz.kherja.app.AppFlavor.hasDriverProfile(appState.role)) {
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
    val context = LocalContext.current
    val onboardingPrefs = remember { context.getSharedPreferences("bubu_prefs", Context.MODE_PRIVATE) }
    var showIntro by rememberSaveable { mutableStateOf(true) }
    val firstLaunch = rememberSaveable { !onboardingPrefs.getBoolean("onboarding_seen", false) }
    if (showIntro) {
        // Aqua pre-login flow: motion splash -> language chooser -> (passenger) 3 intro pages.
        BubuIntroFlow(settingsVm, firstLaunch, legalVm, container.consent) {
            onboardingPrefs.edit().putBoolean("onboarding_seen", true).apply()
            showIntro = false
        }
        return
    }
    // Once the intro is over and the NavHost exists, go where the restored session belongs (same targets as a fresh sign-in).
    LaunchedEffect(restoredUser) {
        val user = restoredUser ?: return@LaunchedEffect
        val target = if (dz.kherja.app.AppFlavor.sideAfterSignIn(context, user.role)) Routes.DRIVER_ROLE else Routes.PASSENGER_HOME
        // The NavHost graph is built inside Scaffold's subcomposition; never let a navigate that races it crash the start.
        runCatching { navController.navigate(target) { popUpTo(Routes.AUTH_PHONE) { inclusive = true } } }
    }
    Scaffold(
    ) { padding ->
        Box(modifier = Modifier.padding(padding)) {
            // Transitions (design-reference motion, ui/glass/motion): every page enters with `pageIn`
            // (fade + scale .992 → 1, 360 ms) and the old page leaves with the 180 ms surface-exit fade, so the
            // two never double-expose text. Tab roots switch without animation. Reduce Motion → none.
            val motion = dz.kherja.app.ui.glass.motion.bubuMotion()
            val pushEnter: androidx.compose.animation.AnimatedContentTransitionScope<androidx.navigation.NavBackStackEntry>.() -> EnterTransition = { motion.pageEnter() }
            val pushExit: androidx.compose.animation.AnimatedContentTransitionScope<androidx.navigation.NavBackStackEntry>.() -> ExitTransition = { motion.pageExit() }
            val pushPopEnter = pushEnter
            val pushPopExit = pushExit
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
                    dz.kherja.app.ui.screens.passenger.glass.AuthFlowGlass(
                        appState = appState,
                        authVm = authVm,
                        navController = navController
                    )
                }
                // Passenger app only (R8 drops the branch in BUBU Driver: IS_DRIVER_APP is a constant).
                composable(
                    Routes.PASSENGER_HOME,
                    enterTransition = noTransitionEnter,
                    exitTransition = noTransitionExit,
                    popEnterTransition = noTransitionEnter,
                    popExitTransition = noTransitionExit
                ) {
                    dz.kherja.app.ui.screens.passenger.glass.PassengerGlassFlow(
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
                        legalVm = legalVm,
                        navController = navController
                    )
                }
                // Driver app only: dashboard, onboarding/registration/documents (DriverGlassFlow).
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
                run {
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
                        DriverDocumentsScreen(vm = driverVm, navController = navController)
                    }
                    composable(Routes.DRIVER_ACCESS) {
                        dz.kherja.app.ui.screens.driver.DriverAccessScreen(navController = navController)
                    }
                }
                // Split apps: the other role's account lands here (polite pointer to the other app).
                composable(Routes.WRONG_APP) {
                    dz.kherja.app.ui.screens.safety.WrongAppRoute(
                        driverAccount = appState.role == UserRole.DRIVER,
                        onSignOut = {
                            appState.signOut()
                            navController.navigate(Routes.AUTH_PHONE) { popUpTo(0) { inclusive = true } }
                        }
                    )
                }
                // SOS (CONTRACTS_V2 §2) — both apps.
                composable(
                    Routes.SOS,
                    arguments = listOf(
                        androidx.navigation.navArgument("rideId") { type = androidx.navigation.NavType.StringType; defaultValue = "" },
                        androidx.navigation.navArgument("tripId") { type = androidx.navigation.NavType.StringType; defaultValue = "" },
                    )
                ) { entry ->
                    dz.kherja.app.ui.screens.safety.SosRoute(
                        container,
                        entry.arguments?.getString("rideId")?.takeIf { it.isNotBlank() },
                        entry.arguments?.getString("tripId")?.takeIf { it.isNotBlank() },
                        navController
                    )
                }
                composable(Routes.EMERGENCY_CONTACTS) {
                    dz.kherja.app.ui.screens.safety.EmergencyContactsRoute(container, navController)
                }
                // Account / support routes (reached from the driver app and from deep links): the same Aqua glass screens the
                // passenger inner host uses — no separate legacy Material copies.
                composable(Routes.SETTINGS) {
                    dz.kherja.app.ui.screens.passenger.glass.SettingsScreenGlass(appState, settingsVm, navController, navController)
                }
                composable(Routes.LANGUAGE) { dz.kherja.app.ui.screens.passenger.glass.LanguageScreenGlass(settingsVm, navController) }
                composable(Routes.PRIVACY_SECURITY) {
                    dz.kherja.app.ui.screens.passenger.glass.PrivacySecurityScreenGlass(appState, navController, navController)
                }
                composable("delete_account") {
                    dz.kherja.app.ui.screens.passenger.glass.DeleteAccountScreenGlass(appState, navController, navController)
                }
                composable(Routes.PRIVACY) {
                    dz.kherja.app.ui.screens.passenger.glass.LegalScreenGlass("privacy", settingsVm, legalVm, navController)
                }
                composable(Routes.TERMS) {
                    dz.kherja.app.ui.screens.passenger.glass.LegalScreenGlass("terms", settingsVm, legalVm, navController)
                }
                composable(Routes.SAVED_PLACES) {
                    dz.kherja.app.ui.screens.passenger.glass.SavedPlacesScreenGlass(savedPlacesVm, navController)
                }
                composable(Routes.PAYMENT_METHODS) { dz.kherja.app.ui.screens.passenger.glass.PaymentMethodsScreenGlass(navController) }
                composable(Routes.SYNC_LIST) { dz.kherja.app.ui.screens.passenger.glass.SyncListScreenGlass(navController) }
                composable(Routes.SUPPORT) { dz.kherja.app.ui.screens.passenger.glass.SupportScreenGlass(navController) }
                composable("support_new") { dz.kherja.app.ui.screens.passenger.glass.NewTicketScreenGlass(navController) }
                composable(
                    Routes.SUPPORT_TICKET,
                    arguments = listOf(androidx.navigation.navArgument("id") { type = androidx.navigation.NavType.StringType })
                ) { entry ->
                    dz.kherja.app.ui.screens.passenger.glass.TicketDetailScreenGlass(entry.arguments?.getString("id").orEmpty(), navController)
                }
                composable(Routes.NOTIFICATIONS) { dz.kherja.app.ui.screens.passenger.glass.NotificationsScreenGlass(navController) }
            }
        }
    }
}
