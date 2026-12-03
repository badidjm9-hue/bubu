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
fun PassengerHomeScreenGlass(appState: AppState, nav: NavController, outerNav: NavController) {
    val c = rememberContainer()
    var unread by remember { mutableStateOf(0) }
    LaunchedEffect(Unit) { runCatching { unread = c.api.listNotifications().unreadCount } }
    val hour = remember { Calendar.getInstance().get(Calendar.HOUR_OF_DAY) }
    val greeting = stringResource(when { hour < 12 -> R.string.gs_home_greeting_morning; hour < 18 -> R.string.gs_home_greeting_afternoon; else -> R.string.gs_home_greeting_evening })
    var showBusiness by remember { mutableStateOf(false) }
    BubuTheme {
        PassengerHomeContent(
            PassengerHomeState(greeting, appState.currentUser?.fullName.orEmpty(), unread),
            PassengerHomeActions(
                onBell = { nav.navigate(Routes.NOTIFICATIONS) }, onAvatar = { nav.navigate(Routes.PROFILE) },
                onSearch = { nav.navigate(Routes.RIDE_PICKUP) }, onFilter = { nav.navigate(Routes.ALL_SERVICES) }, onAi = { nav.navigate(Routes.BUBU_CHAT) },
                onBookRide = { nav.navigate(Routes.BOOK_RIDE) }, onRides = { nav.navigate(Routes.BOOK_RIDE) }, onDelivery = { nav.navigate(Routes.DELIVERY_HOME) },
                onParcels = { nav.navigate(Routes.PARCEL) }, onBusiness = { nav.navigate(Routes.BUSINESS) }, onSeeAllServices = { nav.navigate(Routes.ALL_SERVICES) },
            )
        )
    }
}

@Composable
fun AllServicesScreenGlass(nav: NavController) {
    var sheet by remember { mutableStateOf(false) }
    BubuTheme {
        AllServicesContent(
            AllServicesActions(
                onBack = { nav.popBackStack() }, onRides = { nav.navigate(Routes.BOOK_RIDE) }, onFood = { nav.navigate(Routes.FOOD_RESTAURANTS) }, onGoods = { nav.navigate(Routes.GOODS_DELIVERY) },
                onParcels = { nav.navigate(Routes.PARCEL) }, onOfflineSms = { nav.navigate(Routes.OFFLINE_REQUEST) }, onBusiness = { sheet = true }, onSupport = { nav.navigate(Routes.SUPPORT) },
            ), sheet, { sheet = false }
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
private val TAB_ROUTES = listOf(Routes.PASSENGER_HOME, Routes.MY_RIDES, Routes.ACTIVITY, Routes.PROFILE)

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
    val driverOffersVm: dz.kherja.app.ui.viewmodel.DriverOffersViewModel = androidx.lifecycle.viewmodel.compose.viewModel(
        factory = dz.kherja.app.viewModelFactory { dz.kherja.app.ui.viewmodel.DriverOffersViewModel(container.rideRepository) }
    )
    val pendingLink = appState.pendingDeepLink
    LaunchedEffect(pendingLink) {
        when (val link = pendingLink) {
            is DeepLink.Ride -> { appState.consumeDeepLink(); passengerVm.openRide(link.id)?.let { route -> nav.navigate(route) { launchSingleTop = true } } }
            is DeepLink.Parcel -> { appState.consumeDeepLink(); if (parcelVm.openParcel(link.id)) nav.navigate(Routes.PARCEL_TRACKING) { launchSingleTop = true } }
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
        BubuNavItem(Routes.MY_RIDES, stringResource(R.string.glass_nav_trips), "directions_car"),
        BubuNavItem(Routes.ACTIVITY, stringResource(R.string.glass_nav_deliveries), "local_shipping"),
        BubuNavItem(Routes.PROFILE, stringResource(R.string.glass_nav_profile), "person"),
    )
    val none: androidx.compose.animation.AnimatedContentTransitionScope<androidx.navigation.NavBackStackEntry>.() -> EnterTransition = { EnterTransition.None }
    val noneX: androidx.compose.animation.AnimatedContentTransitionScope<androidx.navigation.NavBackStackEntry>.() -> ExitTransition = { ExitTransition.None }
    val goTab: (String) -> Unit = { r -> nav.navigate(r) { popUpTo(Routes.PASSENGER_HOME) { inclusive = false }; launchSingleTop = true } }
    Box(Modifier.fillMaxSize()) {
        NavHost(nav, startDestination = Routes.PASSENGER_HOME, modifier = Modifier.fillMaxSize(), enterTransition = none, exitTransition = noneX, popEnterTransition = none, popExitTransition = noneX) {
            // tabs
            composable(Routes.PASSENGER_HOME) { PassengerHomeScreenGlass(appState, nav, navController) }
            composable(Routes.MY_RIDES) { MyTripsScreenGlass(passengerVm, nav) }
            composable(Routes.ACTIVITY) { MyDeliveriesScreenGlass(foodVm, goodsVm, parcelVm, nav) }
            composable(Routes.PROFILE) { ProfileScreenGlass(appState, nav, navController) }
            composable(Routes.ALL_SERVICES) { AllServicesScreenGlass(nav) }
            composable(Routes.BUSINESS) { BusinessHubScreenGlass(nav) }
            // ride booking P15-P20
            composable(Routes.BOOK_RIDE) { RideServiceScreenGlass(passengerVm, nav) }
            composable(Routes.RIDE_PICKUP) { LocationPickerScreenGlass(LocationKind.PICKUP, passengerVm, savedPlacesVm, nav) }
            composable(Routes.RIDE_DESTINATION) { LocationPickerScreenGlass(LocationKind.DESTINATION, passengerVm, savedPlacesVm, nav) }
            composable(Routes.RIDE_ROUTE) { RoutePreviewScreenGlass(passengerVm, nav) }
            composable(Routes.RIDE_VEHICLE) { VehicleSelectionScreenGlass(passengerVm, nav) }
            composable(Routes.RIDE_FARE) { FareProposalScreenGlass(passengerVm, nav) }
            // negotiation, trip, rating, receipt, cancel P21-P31
            composable(Routes.FINDING_DRIVER) { RideSearchScreenGlass(passengerVm, negotiationVm, driverOffersVm, nav) }
            composable(Routes.COUNTER_OFFER, listOf(navArgument("offerId") { type = NavType.StringType })) { CounterOfferScreenGlass(it.arguments?.getString("offerId").orEmpty(), passengerVm, negotiationVm, nav) }
            composable(Routes.ACTIVE_TRIP) { ActiveTripScreenGlass(passengerVm, nav) }
            composable(Routes.RIDE_RATING) { RideRatingScreenGlass(passengerVm, nav) }
            composable(Routes.RIDE_RECEIPT) { RideReceiptScreenGlass(passengerVm, nav) }
            composable(Routes.RIDE_CANCEL) { CancelRideScreenGlass(passengerVm, nav) }
            composable(Routes.TRIP_DETAILS, listOf(navArgument("rideId") { type = NavType.StringType })) { TripDetailsScreenGlass(it.arguments?.getString("rideId").orEmpty(), passengerVm, nav) }
            // parcels P40-P48, P53-P54
            composable(Routes.PARCEL) { ParcelHomeScreenGlass(parcelVm, nav) }
            composable(Routes.PARCEL_PACKAGE) { ParcelPackageScreenGlass(parcelVm, nav) }
            composable(Routes.PARCEL_SENDER) { ParcelSenderScreenGlass(parcelVm, appState, nav) }
            composable(Routes.PARCEL_RECIPIENT) { ParcelRecipientScreenGlass(parcelVm, nav) }
            composable(Routes.PARCEL_PRICE) { ParcelPriceScreenGlass(parcelVm, nav) }
            composable(Routes.PARCEL_CONFIRM) { ParcelConfirmScreenGlass(parcelVm, nav) }
            composable(Routes.PARCEL_TRACKING) { ParcelTrackingScreenGlass(parcelVm, nav) }
            composable(Routes.PARCEL_PIN) { ParcelPinScreenGlass(parcelVm, nav) }
            composable(Routes.PARCEL_DONE) { ParcelDoneScreenGlass(parcelVm, nav) }
            composable(Routes.PARCEL_DETAILS, listOf(navArgument("id") { type = NavType.StringType })) { ParcelDetailsScreenGlass(it.arguments?.getString("id").orEmpty(), parcelVm, nav) }
            composable("my_parcels") { MyDeliveriesScreenGlass(foodVm, goodsVm, parcelVm, nav, segmentStart = 1) }
            // delivery + food P32-P39, X04-X07
            composable(Routes.DELIVERY_HOME) { DeliveryHomeScreenGlass(savedPlacesVm, nav) }
            composable(Routes.FOOD_RESTAURANTS) { RestaurantsScreenGlass(foodVm, nav) }
            composable(Routes.FOOD_MENU, listOf(navArgument("restaurantId") { type = NavType.StringType })) { MenuScreenGlass(foodVm, it.arguments?.getString("restaurantId").orEmpty(), nav) }
            composable(Routes.FOOD_CART) { CartScreenGlass(foodVm, nav) }
            composable(Routes.DELIVERY_ADDRESS) { DeliveryAddressScreenGlass(foodVm, savedPlacesVm, nav) }
            composable(Routes.GOODS_DELIVERY) { GoodsRequestScreenGlass(goodsVm, savedPlacesVm, nav) }
            composable("delivery_fare_goods") { DeliveryFareScreenGlass(DeliveryKind.GOODS, foodVm, nav) }
            composable(Routes.DELIVERY_FARE) { DeliveryFareScreenGlass(DeliveryKind.FOOD, foodVm, nav) }
            composable("delivery_confirm/{kind}", listOf(navArgument("kind") { type = NavType.StringType })) { DeliveryConfirmScreenGlass(kindOf(it.arguments?.getString("kind")), foodVm, goodsVm, nav) }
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
            composable(Routes.BUBU_CHAT) { BubuChatScreenGlass(bubuChatVm, nav) }
            composable(Routes.OFFLINE_REQUEST) { OfflineSmsScreenGlass(offlineVm, nav) }
        }
        if (showBar) Box(Modifier.align(Alignment.BottomCenter)) {
            BubuTheme { BubuBottomBar(items, route ?: Routes.PASSENGER_HOME, goTab) }
        }
    }
}

private fun kindOf(s: String?) = if (s == "food") DeliveryKind.FOOD else DeliveryKind.GOODS
