package dz.kherja.app.ui.screens.passenger.glass

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.navigation.NavController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import dz.kherja.app.R
import dz.kherja.app.data.model.OfflineRequest
import dz.kherja.app.data.model.OfflineRequestStatus
import dz.kherja.app.data.model.Place
import dz.kherja.app.ui.glass.BubuBottomBar
import dz.kherja.app.ui.glass.BubuNavItem
import dz.kherja.app.ui.glass.BubuTheme
import dz.kherja.app.ui.navigation.AppState
import dz.kherja.app.ui.navigation.DeepLink
import dz.kherja.app.ui.navigation.Routes
import dz.kherja.app.ui.screens.passenger.ai.aiRoutes
import dz.kherja.app.ui.viewmodel.BubuChatViewModel
import dz.kherja.app.ui.viewmodel.FoodViewModel
import dz.kherja.app.ui.viewmodel.GoodsViewModel
import dz.kherja.app.ui.viewmodel.LegalViewModel
import dz.kherja.app.ui.viewmodel.NegotiationViewModel
import dz.kherja.app.ui.viewmodel.OfflineViewModel
import dz.kherja.app.ui.viewmodel.ParcelViewModel
import dz.kherja.app.ui.viewmodel.PassengerViewModel
import dz.kherja.app.ui.viewmodel.SavedPlacesViewModel
import dz.kherja.app.ui.viewmodel.SettingsViewModel
import java.util.Calendar

// ---------------------------------------------------------------------------------------------------------------------
// Home wiring (P13) — real name, real unread count (GET /notifications). The per-km delivery price is shown only when
// the server tells us; the Stitch sample "From 90 DZD/km" is never hard-coded.
// ---------------------------------------------------------------------------------------------------------------------
@Composable
fun PassengerHomeScreenGlass(appState: AppState, nav: NavController, outerNav: NavController, passengerVm: PassengerViewModel, savedVm: SavedPlacesViewModel?) {
    val c = rememberContainer()
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val memory = remember { RideMemory(ctx) }
    var unread by remember { mutableStateOf(0) }
    LaunchedEffect(Unit) { runCatching { unread = c.api.listNotifications().unreadCount } }
    LaunchedEffect(Unit) { savedVm?.refresh(); passengerVm.restoreActiveRide() }
    val ride by passengerVm.currentRide.collectAsState()
    val fresh by (savedVm?.places ?: remember { kotlinx.coroutines.flow.MutableStateFlow(emptyList<dz.kherja.app.data.model.SavedAddress>()) }).collectAsState()
    LaunchedEffect(fresh) { if (fresh.isNotEmpty()) memory.cacheSavedPlaces(fresh) }
    val saved = SavedPlacesCache.effective(fresh, remember { memory.savedPlaces() })
    val hour = remember { Calendar.getInstance().get(Calendar.HOUR_OF_DAY) }
    val greeting = stringResource(when { hour < 12 -> R.string.gs_home_greeting_morning; hour < 18 -> R.string.gs_home_greeting_afternoon; else -> R.string.gs_home_greeting_evening })
    // One-tap destinations: Home, Work, then the last places actually requested (max 3 in total, no duplicates).
    val quick = remember(saved) { QuickPlaces.build(orderedSaved(saved), memory.recents()) }
    val openRide = ride?.takeIf { it.status.isActive }
    // Home shows only the places the passenger SAVED (Home / Work) as chips, never recents.
    val quickLabels = quick.filter { it.icon != "history" }.map { QuickPlaceUi(it.id, it.title, it.icon) }
    val features = PassengerFeatures(c.capabilities.capabilities.collectAsState().value)
    var vehicle by remember { mutableStateOf(memory.lastVehicle()) }
    val nearby by rememberNearbyDrivers(vehicle)
    fun newRequest() { startRideRequest(passengerVm, memory); passengerVm.selectVehicle(vehicle) }
    val here by c.locationService.lastLocation.collectAsState()
    BubuTheme {
        PassengerHomeContent(
            PassengerHomeState(greeting, appState.currentUser?.fullName.orEmpty(), unread, quickPlaces = quickLabels, activeRide = openRide?.let {
                ActiveRideUi(it.dropoff.displayName, searching = it.status in PassengerViewModel.OPEN_STATUSES)
            }, showAssistant = features.assistant,
                offline = when { features.smsFallback -> OfflineEntry.SMS; features.mesh -> OfflineEntry.MESH; else -> null },
                selectedVehicle = vehicle, nearbyDrivers = nearby),
            PassengerHomeActions(
                onBell = { nav.navigate(Routes.NOTIFICATIONS) }, onAvatar = { nav.navigate(Routes.PROFILE) },
                onWhereTo = { newRequest(); nav.navigate(Routes.RIDE_DESTINATION) },
                onQuickPlace = { id -> quick.firstOrNull { it.id == id }?.let { q -> newRequest(); passengerVm.setDestination(q.place); nav.navigate(Routes.RIDE_FARE) } },
                onOpenRide = { openRide?.let { nav.navigate(resumeRouteFor(it)) } },
                onAi = { nav.navigate(Routes.BUBU_CHAT) },
                onRides = { newRequest(); nav.navigate(Routes.RIDE_DESTINATION) }, onDelivery = { nav.navigate(Routes.DELIVERY_HOME) },
                onParcels = { nav.navigate(Routes.PARCEL) }, onSeeAllServices = { nav.navigate(Routes.ALL_SERVICES) },
                onVehicle = { vehicle = it }, onAddPlace = { nav.navigate(Routes.SAVED_PLACES) },
                onOffline = { if (features.smsFallback) nav.navigate(Routes.OFFLINE_REQUEST) else nav.navigate(dz.kherja.app.ui.screens.mesh.MeshEntry.PASSENGER_HUB) },
            ),
            map = { m, pad -> dz.kherja.app.ui.shared.KherjaMap(modifier = m, fill = true, userLatitude = here?.latitude, userLongitude = here?.longitude, attributionPadding = pad) },
        )
    }
}

@Composable
fun AllServicesScreenGlass(nav: NavController) {
    val features = PassengerFeatures(rememberContainer().capabilities.capabilities.collectAsState().value)
    BubuTheme {
        AllServicesContent(
            AllServicesActions(
                onBack = { nav.popBackStack() }, onRides = { nav.navigate(Routes.BOOK_RIDE) }, onFood = { nav.navigate(Routes.FOOD_RESTAURANTS) }, onGoods = { nav.navigate(Routes.GOODS_DELIVERY) },
                onParcels = { nav.navigate(Routes.PARCEL) }, onOfflineSms = { nav.navigate(Routes.OFFLINE_REQUEST) }, onSupport = { nav.navigate(Routes.SUPPORT) },
                onMesh = if (features.mesh) ({ nav.navigate(dz.kherja.app.ui.screens.mesh.MeshEntry.PASSENGER_HUB) }) else null,
            ), showFood = features.food, showSms = features.smsFallback
        )
    }
}

// ---------------------------------------------------------------------------------------------------------------------
// X01 BUBU chat + X02 offline SMS wiring
// ---------------------------------------------------------------------------------------------------------------------
@Composable
fun BubuChatScreenGlass(vm: BubuChatViewModel, nav: NavController) {
    val messages by vm.messages.collectAsState(); val input by vm.inputText.collectAsState(); val typing by vm.isTyping.collectAsState()
    val loading by vm.isLoadingHistory.collectAsState(); val err by vm.error.collectAsState(); val rate by vm.rateLimitSecondsRemaining.collectAsState(); val online by rememberOnline()
    LaunchedEffect(Unit) { vm.loadHistory() }
    val greeting = stringResource(R.string.bubu_chat_greeting); val offlineReply = stringResource(R.string.bubu_chat_offline_reply)
    val chipTexts = vm.quickChips.map { stringResource(it) }
    val ui = ChatUiState(
        messages.map { m ->
            ChatMessageUi(m.id, m.isUser, m.text ?: if (m.isGreeting) greeting else if (m.isOfflineCached) offlineReply else "", m.isPending, m.isOfflineCached, m.ticketId, m.actions.map { it.label to it.label })
        }, input, typing, loading, !online, chipTexts, rate, if (err != null && err != "bubu_rate_limited") err else null
    )
    BubuTheme {
        BubuChatContent(ui, ChatActions(
            onBack = { nav.popBackStack() }, onInput = vm::setInputText, onSend = vm::sendInput, onChip = vm::sendChipText, onRetry = vm::retryPending,
            onAction = { label -> messages.flatMap { it.actions }.firstOrNull { it.label == label }?.let(vm::sendAction) }
        ))
    }
}

@Composable
fun OfflineSmsScreenGlass(vm: OfflineViewModel, nav: NavController) {
    val context = LocalContext.current
    val phone by vm.phone.collectAsState(); val pickup by vm.pickup.collectAsState(); val dropoff by vm.dropoff.collectAsState(); val vehicle by vm.vehicleType.collectAsState()
    val req by vm.request.collectAsState(); val queued by vm.queuedOffline.collectAsState(); val fare by vm.proposedFare.collectAsState()
    val saved by vm.savedRequests.collectAsState(initial = emptyList())
    var fareText by remember { mutableStateOf(if (fare > 0) fare.toInt().toString() else "") }
    var submitted by remember { mutableStateOf(false) }
    val statusText = req?.let { r ->
        stringResource(when (r.status) {
            OfflineRequestStatus.PENDING_SMS -> R.string.gs_off_status_pending_sms; OfflineRequestStatus.DISPATCHED -> R.string.gs_off_status_dispatched
            OfflineRequestStatus.ACCEPTED -> R.string.gs_off_status_accepted; OfflineRequestStatus.MATCHED -> R.string.gs_off_status_matched
            OfflineRequestStatus.EXPIRED -> R.string.gs_off_status_expired; OfflineRequestStatus.FAILED -> R.string.gs_off_status_failed
        })
    } ?: if (queued) stringResource(R.string.gs_off_status_queued) else null
    BubuTheme {
        OfflineSmsContent(
            OfflineSmsUiState(
                phone, pickup.addressText.takeIf { it != Place.hayHydra.addressText || submitted } ?: pickup.addressText, dropoff.addressText, vehicle, fareText, vm.smsText(),
                phoneError = submitted && phone.isBlank(), pickupError = submitted && pickup.addressText.isBlank(), dropoffError = submitted && dropoff.addressText.isBlank(),
                queuedOffline = queued, statusText = statusText, statusBooked = req?.isConfirmedBooking == true, gatewayKnown = OfflineRequest.GATEWAY_NUMBER != null, savedCount = saved.size,
            ),
            OfflineSmsActions(
                onBack = { nav.popBackStack() }, onPhone = vm::setPhone, onPickup = { vm.setPickup(Place(addressText = it)) }, onDropoff = { vm.setDropoff(Place(addressText = it)) },
                onVehicle = vm::setVehicleType, onFare = { fareText = it.filter(Char::isDigit); vm.setProposedFare(fareText.toDoubleOrNull() ?: 0.0) },
                onSubmit = { submitted = true; if (phone.isNotBlank() && pickup.addressText.isNotBlank() && dropoff.addressText.isNotBlank()) vm.submit() },
                onOpenSms = { smsPhone(context, OfflineRequest.GATEWAY_NUMBER, vm.smsText()) },
                onCheckStatus = { req?.id?.let(vm::checkStatus) },
            )
        )
    }
}

// ---------------------------------------------------------------------------------------------------------------------
// The passenger shell: inner NavHost + Stitch bottom bar (Home · My Trips · Deliveries · Profile).
// ---------------------------------------------------------------------------------------------------------------------
private val TAB_ROUTES = listOf(Routes.PASSENGER_HOME, Routes.MY_RIDES, Routes.ACTIVITY, Routes.WALLET, Routes.PROFILE)

@Composable
fun PassengerGlassFlow(
    appState: AppState,
    passengerVm: PassengerViewModel,
    parcelVm: ParcelViewModel,
    negotiationVm: NegotiationViewModel,
    goodsVm: GoodsViewModel,
    offlineVm: OfflineViewModel,
    settingsVm: SettingsViewModel,
    bubuChatVm: BubuChatViewModel,
    foodVm: FoodViewModel,
    savedPlacesVm: SavedPlacesViewModel,
    legalVm: LegalViewModel,
    navController: NavController,
) {
    val nav = rememberNavController()
    val container = rememberContainer()
    val aiChatVm = dz.kherja.app.ui.screens.passenger.ai.rememberAiChatViewModel(settingsVm)
    val aiOn = PassengerFeatures(container.capabilities.capabilities.collectAsState().value).assistant
    val bubuEnabled by settingsVm.bubuEnabled.collectAsState()
    val driverOffersVm: dz.kherja.app.ui.viewmodel.DriverOffersViewModel = androidx.lifecycle.viewmodel.compose.viewModel(
        factory = dz.kherja.app.viewModelFactory { dz.kherja.app.ui.viewmodel.DriverOffersViewModel(container.rideRepository) }
    )
    val pendingLink = appState.pendingDeepLink
    LaunchedEffect(pendingLink) {
        when (val link = pendingLink) {
            is DeepLink.Ride -> { appState.consumeDeepLink(); passengerVm.openRide(link.id)?.let { route -> nav.navigate(route) { launchSingleTop = true } } }
            is DeepLink.Parcel -> { appState.consumeDeepLink(); if (parcelVm.openParcel(link.id)) nav.navigate(Routes.PARCEL_TRACKING) { launchSingleTop = true } }
            is DeepLink.Bubu -> { appState.consumeDeepLink(); if (aiOn) nav.navigate(Routes.BUBU_CHAT) { launchSingleTop = true } }
            else -> Unit
        }
    }
    val ride by passengerVm.currentRide.collectAsState(); val parcel by parcelVm.bookedParcel.collectAsState()
    LaunchedEffect(ride?.id, parcel?.id) { bubuChatVm.setContext(ride?.id, parcel?.id) }
    val entry by nav.currentBackStackEntryAsState()
    val route = entry?.destination?.route
    val showBar = route in TAB_ROUTES
    val items = listOf(
        BubuNavItem(Routes.PASSENGER_HOME, stringResource(R.string.glass_nav_home), "home"),
        BubuNavItem(Routes.MY_RIDES, stringResource(R.string.glass_nav_trips), "s_trips"),
        BubuNavItem(Routes.WALLET, stringResource(R.string.gd_wallet_title), "account_balance_wallet"),
        BubuNavItem(Routes.PROFILE, stringResource(R.string.glass_nav_profile), "person"),
    )
    // Reference `pageIn` / surface-exit for every inner page (ui/glass/motion); Reduce Motion → none.
    val motion = dz.kherja.app.ui.glass.motion.bubuMotion()
    val none: androidx.compose.animation.AnimatedContentTransitionScope<androidx.navigation.NavBackStackEntry>.() -> EnterTransition = { motion.pageEnter() }
    val noneX: androidx.compose.animation.AnimatedContentTransitionScope<androidx.navigation.NavBackStackEntry>.() -> ExitTransition = { motion.pageExit() }
    val goTab: (String) -> Unit = { r -> nav.navigate(r) { popUpTo(Routes.PASSENGER_HOME) { inclusive = false }; launchSingleTop = true } }
    var navPx by remember { mutableStateOf(0) }
    val density = androidx.compose.ui.platform.LocalDensity.current
    val navHeight = if (navPx > 0) with(density) { navPx.toDp() } else null
    androidx.compose.runtime.CompositionLocalProvider(dz.kherja.app.ui.glass.LocalBubuNavHeight provides navHeight) {
    Box(Modifier.fillMaxSize()) {
        NavHost(nav, startDestination = Routes.PASSENGER_HOME, modifier = Modifier.fillMaxSize(), enterTransition = none, exitTransition = noneX, popEnterTransition = none, popExitTransition = noneX) {
            // tabs
            composable(Routes.PASSENGER_HOME) { PassengerHomeScreenGlass(appState, nav, navController, passengerVm, savedPlacesVm) }
            composable(Routes.MY_RIDES) { MyTripsScreenGlass(passengerVm, nav) }
            composable(Routes.ACTIVITY) { MyDeliveriesScreenGlass(foodVm, goodsVm, parcelVm, nav) }
            composable(Routes.PROFILE) { ProfileScreenGlass(appState, nav, navController) }
            composable(Routes.ALL_SERVICES) { AllServicesScreenGlass(nav) }
            // ride request: Where to? -> Confirm (-> Finding a driver below). BOOK_RIDE is kept only as a redirect for old entry points.
            composable(Routes.BOOK_RIDE) { RideEntryRedirect(passengerVm, nav) }
            composable(Routes.RIDE_DESTINATION) { WhereToScreenGlass(LocationKind.DESTINATION, passengerVm, savedPlacesVm, nav) }
            composable(Routes.RIDE_PICKUP) { WhereToScreenGlass(LocationKind.PICKUP, passengerVm, savedPlacesVm, nav) }
            composable("ride_map_pick/{kind}", listOf(navArgument("kind") { type = NavType.StringType })) { MapPinPickerScreenGlass(if (it.arguments?.getString("kind") == LocationKind.PICKUP.name) LocationKind.PICKUP else LocationKind.DESTINATION, passengerVm, nav) }
            composable(Routes.RIDE_FARE) { RideConfirmScreenGlass(passengerVm, nav, appState.currentUser?.gender) }
            // negotiation, trip, rating, receipt, cancel P21-P31
            composable(Routes.FINDING_DRIVER) { RideSearchScreenGlass(passengerVm, negotiationVm, driverOffersVm, nav) }
            composable(Routes.COUNTER_OFFER, listOf(navArgument("offerId") { type = NavType.StringType })) { CounterOfferScreenGlass(it.arguments?.getString("offerId").orEmpty(), passengerVm, negotiationVm, nav) }
            composable(Routes.ACTIVE_TRIP) { ActiveTripScreenGlass(passengerVm, nav) }
            // SOS + emergency contacts (CONTRACTS_V2 §2), reachable from trip / delivery / profile screens.
            composable(Routes.SOS, arguments = listOf(
                androidx.navigation.navArgument("rideId") { type = androidx.navigation.NavType.StringType; defaultValue = "" },
                androidx.navigation.navArgument("tripId") { type = androidx.navigation.NavType.StringType; defaultValue = "" },
            )) { e -> dz.kherja.app.ui.screens.safety.SosRoute(container, e.arguments?.getString("rideId")?.ifBlank { null }, e.arguments?.getString("tripId")?.ifBlank { null }, nav) }
            composable(Routes.EMERGENCY_CONTACTS) { dz.kherja.app.ui.screens.safety.EmergencyContactsRoute(container, nav) }
            // BUBU Mesh (m01–m06, mesh agent): offline BLE relay; confirmed requests open the normal trip details.
            dz.kherja.app.ui.screens.mesh.MeshEntry.register(this, nav, onSos = { nav.navigate(Routes.sos()) }, onOpenLiveRequest = { id -> nav.navigate("trip_details/$id") })
            composable(Routes.RIDE_RATING) { RideRatingScreenGlass(passengerVm, nav) }
            composable(Routes.RIDE_RECEIPT) { RideReceiptScreenGlass(passengerVm, nav) }
            composable(Routes.RIDE_CANCEL) { CancelRideScreenGlass(passengerVm, nav) }
            composable(Routes.TRIP_DETAILS, listOf(navArgument("rideId") { type = NavType.StringType })) { TripDetailsScreenGlass(it.arguments?.getString("rideId").orEmpty(), passengerVm, nav) }
            // parcels P40-P48, P53-P54
            composable(Routes.PARCEL) { ParcelRequestScreenGlass(parcelVm, appState, savedPlacesVm, nav) }
            composable(Routes.PARCEL_TRACKING) { ParcelTrackingScreenGlass(parcelVm, nav) }
            composable(Routes.PARCEL_PIN) { ParcelPinScreenGlass(parcelVm, nav) }
            composable(Routes.PARCEL_DONE) { ParcelDoneScreenGlass(parcelVm, nav) }
            composable(Routes.PARCEL_DETAILS, listOf(navArgument("id") { type = NavType.StringType })) { ParcelDetailsScreenGlass(it.arguments?.getString("id").orEmpty(), parcelVm, nav) }
            composable("my_parcels") { MyDeliveriesScreenGlass(foodVm, goodsVm, parcelVm, nav, segmentStart = 1) }
            // delivery + food P32-P39, X04-X07
            composable(Routes.DELIVERY_HOME) { DeliveryHomeScreenGlass(savedPlacesVm, nav) }
            composable(Routes.FOOD_RESTAURANTS) { RestaurantsScreenGlass(foodVm, nav) }
            composable(Routes.FOOD_MENU, listOf(navArgument("restaurantId") { type = NavType.StringType })) { MenuScreenGlass(foodVm, it.arguments?.getString("restaurantId").orEmpty(), nav) }
            composable(Routes.FOOD_CART) { FoodReviewScreenGlass(foodVm, savedPlacesVm, nav) }
            composable(Routes.GOODS_DELIVERY) { GoodsRequestScreenGlass(goodsVm, savedPlacesVm, nav) }
            composable(Routes.DELIVERY_TRACKING, listOf(navArgument("kind") { type = NavType.StringType }, navArgument("id") { type = NavType.StringType })) {
                DeliveryTrackingScreenGlass(kindOf(it.arguments?.getString("kind")), it.arguments?.getString("id").orEmpty(), foodVm, goodsVm, nav)
            }
            composable(Routes.DELIVERY_COMPLETED_ROUTE, listOf(navArgument("kind") { type = NavType.StringType }, navArgument("id") { type = NavType.StringType })) {
                DeliveryCompletedScreenGlass(kindOf(it.arguments?.getString("kind")), it.arguments?.getString("id").orEmpty(), foodVm, goodsVm, nav)
            }
            composable(Routes.DELIVERY_DETAILS, listOf(navArgument("kind") { type = NavType.StringType }, navArgument("id") { type = NavType.StringType })) {
                DeliveryDetailsScreenGlass(kindOf(it.arguments?.getString("kind")), it.arguments?.getString("id").orEmpty(), foodVm, goodsVm, nav)
            }
            // account / support / legal / extras
            composable(Routes.WALLET) { WalletScreenGlass(nav) }
            composable(Routes.PAYMENT_DETAILS, listOf(navArgument("id") { type = NavType.StringType })) { PaymentDetailsScreenGlass(it.arguments?.getString("id").orEmpty(), nav) }
            composable(Routes.PAYMENT_METHODS) { PaymentMethodsScreenGlass(nav) }
            composable(Routes.NOTIFICATIONS) { NotificationsScreenGlass(nav) }
            composable(Routes.EDIT_PROFILE) { EditProfileScreenGlass(appState, nav) }
            composable(Routes.SAVED_PLACES) { SavedPlacesScreenGlass(savedPlacesVm, nav) }
            composable(Routes.SUPPORT) { SupportScreenGlass(nav) }
            composable("support_new") { NewTicketScreenGlass(nav) }
            composable(Routes.SUPPORT_TICKET, listOf(navArgument("id") { type = NavType.StringType })) { TicketDetailScreenGlass(it.arguments?.getString("id").orEmpty(), nav) }
            composable(Routes.SETTINGS) { SettingsScreenGlass(appState, settingsVm, nav, navController) }
            composable(Routes.LANGUAGE) { LanguageScreenGlass(settingsVm, nav) }
            composable(Routes.PRIVACY_SECURITY) { PrivacySecurityScreenGlass(appState, nav, navController) }
            composable("delete_account") { DeleteAccountScreenGlass(appState, nav, navController) }
            composable(Routes.PRIVACY) { LegalScreenGlass("privacy", settingsVm, legalVm, nav) }
            composable(Routes.TERMS) { LegalScreenGlass("terms", settingsVm, legalVm, nav) }
            composable(Routes.SYNC_LIST) { SyncListScreenGlass(nav) }
            // BUBU AI chat/history/scheduled rides/routines/memory (ui/screens/passenger/ai); the old rule-based /bubu/chat screen is no longer reachable.
            aiRoutes(nav, aiChatVm, settingsVm)
            composable(Routes.OFFLINE_REQUEST) { OfflineSmsScreenGlass(offlineVm, nav) }
        }
        if (showBar) Box(Modifier.align(Alignment.BottomCenter).onSizeChanged { navPx = it.height }) {
            BubuTheme { BubuBottomBar(items, route ?: Routes.PASSENGER_HOME, goTab) }
        }
        // Floating BUBU AI entry: only on the four main tabs, only when the server says bubu_ai (never over the chat itself).
        if (showBar) dz.kherja.app.ui.screens.passenger.ai.AiFab(aiOn && bubuEnabled && appState.showBubu, settingsVm, { nav.navigate(Routes.BUBU_CHAT) }, { appState.showBubu = false }, Modifier.align(Alignment.BottomEnd))
    }
    }
}

private fun kindOf(s: String?) = if (s == "food") DeliveryKind.FOOD else DeliveryKind.GOODS
