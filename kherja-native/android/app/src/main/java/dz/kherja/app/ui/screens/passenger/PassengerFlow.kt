package dz.kherja.app.ui.screens.passenger

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import kotlinx.coroutines.launch
import androidx.navigation.compose.rememberNavController
import dz.kherja.app.R
import dz.kherja.app.ui.shared.rideStatusLabelRes
import dz.kherja.app.ui.shared.parcelStageLabelRes
import dz.kherja.app.data.model.PaymentMethod
import dz.kherja.app.data.model.Place
import dz.kherja.app.data.model.RideStatus
import dz.kherja.app.data.model.SyncState
import dz.kherja.app.data.model.VehicleType
import dz.kherja.app.ui.navigation.AppState
import dz.kherja.app.ui.navigation.DeepLink
import dz.kherja.app.ui.navigation.Routes
import dz.kherja.app.ui.shared.DriverCard
import dz.kherja.app.ui.shared.formatDzd
import dz.kherja.app.ui.shared.FareCard
import dz.kherja.app.ui.shared.KherjaButton
import dz.kherja.app.ui.shared.KherjaMap
import dz.kherja.app.ui.shared.OfflineBanner
import dz.kherja.app.ui.shared.PlaceCard
import dz.kherja.app.ui.shared.SosShareRow
import dz.kherja.app.ui.shared.SyncStateBadge
import dz.kherja.app.ui.viewmodel.BubuChatViewModel
import dz.kherja.app.ui.viewmodel.GoodsViewModel
import dz.kherja.app.ui.viewmodel.NegotiationViewModel
import dz.kherja.app.ui.viewmodel.OfflineViewModel
import dz.kherja.app.ui.viewmodel.ParcelViewModel
import dz.kherja.app.ui.viewmodel.PassengerViewModel
import dz.kherja.app.ui.viewmodel.SettingsViewModel

/**
 * Passenger flow: Home → BookRide → FindingDriver → ActiveTrip → Payment →
 * Rating, plus My Rides / Parcel / Activity / Profile tabs.
 * Mirrors the iOS passenger screens (P-01..P-13).
 */
@Composable
fun PassengerFlow(
    appState: AppState,
    passengerVm: PassengerViewModel,
    parcelVm: ParcelViewModel,
    negotiationVm: NegotiationViewModel,
    goodsVm: GoodsViewModel,
    offlineVm: OfflineViewModel,
    settingsVm: SettingsViewModel,
    bubuChatVm: BubuChatViewModel? = null,
    navController: NavController
) {
    val innerNav = rememberNavController()
    // Deep-link routing (Phase 5): the RootScreen navigates to this flow
    // first; the link is consumed here once the ride/parcel loads.
    val pendingLink = appState.pendingDeepLink
    LaunchedEffect(pendingLink) {
        when (val link = pendingLink) {
            is DeepLink.Ride -> {
                appState.consumeDeepLink()
                passengerVm.openRide(link.id)?.let { route ->
                    innerNav.navigate(route) { launchSingleTop = true }
                }
            }
            is DeepLink.Parcel -> {
                appState.consumeDeepLink()
                if (parcelVm.openParcel(link.id)) {
                    innerNav.navigate(Routes.PARCEL_TRACKING) { launchSingleTop = true }
                }
            }
            else -> Unit
        }
    }
    // Keep BUBU's context current: it may answer about the ride / parcel
    // the user is looking at right now.
    val currentRideForBubu by passengerVm.currentRide.collectAsState()
    val bookedParcelForBubu by parcelVm.bookedParcel.collectAsState()
    LaunchedEffect(currentRideForBubu?.id, bookedParcelForBubu?.id) {
        bubuChatVm?.setContext(currentRideForBubu?.id, bookedParcelForBubu?.id)
    }
    val tabs = listOf(
        Routes.PASSENGER_HOME to R.string.tab_home,
        Routes.MY_RIDES to R.string.tab_my_rides,
        Routes.PARCEL to R.string.tab_parcel,
        Routes.ACTIVITY to R.string.tab_activity,
        Routes.PROFILE to R.string.tab_profile
    )
    Scaffold(
        bottomBar = {
            NavigationBar {
                tabs.forEach { (route, labelRes) ->
                    NavigationBarItem(
                        selected = false,
                        onClick = {
                            innerNav.navigate(route) {
                                popUpTo(Routes.PASSENGER_HOME) { inclusive = false }
                                launchSingleTop = true
                            }
                        },
                        icon = {},
                        label = { Text(stringResource(labelRes)) }
                    )
                }
            }
        }
    ) { padding ->
        NavHost(
            navController = innerNav,
            startDestination = Routes.PASSENGER_HOME,
            modifier = Modifier.padding(padding)
        ) {
            composable(Routes.PASSENGER_HOME) {
                PassengerHomeScreen(appState, passengerVm, innerNav)
            }
            composable(Routes.BOOK_RIDE) {
                BookRideScreen(passengerVm, innerNav)
            }
            composable(Routes.FINDING_DRIVER) {
                FindingDriverScreen(passengerVm, negotiationVm, innerNav)
            }
            composable(Routes.AGREED_FARE) {
                val agreed by negotiationVm.agreedRide.collectAsState()
                val ride by passengerVm.currentRide.collectAsState()
                (agreed ?: ride)?.let { AgreedFareScreen(ride = it, nav = innerNav) }
            }
            composable(Routes.GOODS_DELIVERY) {
                GoodsDeliveryScreen(goodsVm, innerNav)
            }
            composable(Routes.OFFLINE_REQUEST) {
                OfflineRequestScreen(offlineVm, appState.currentUser?.phone ?: "")
            }
            composable(Routes.ACTIVE_TRIP) {
                ActiveTripScreen(passengerVm, innerNav)
            }
            composable(Routes.MY_RIDES) {
                MyRidesScreen(passengerVm, innerNav)
            }
            composable(Routes.PARCEL) {
                ParcelBookingScreen(parcelVm, innerNav)
            }
            composable(Routes.PARCEL_TRACKING) {
                ParcelTrackingScreen(parcelVm, innerNav)
            }
            composable(Routes.ACTIVITY) {
                ActivityScreen(passengerVm, parcelVm)
            }
            composable(Routes.PROFILE) {
                PassengerProfileScreen(appState, passengerVm, navController)
            }
        }
    }
}

@Composable
fun PassengerHomeScreen(appState: AppState, vm: PassengerViewModel, nav: NavController) {
    val user = appState.currentUser
    val pickup by vm.pickup.collectAsState()
    val destination by vm.destination.collectAsState()
    LazyColumn(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        item {
            OfflineBanner()
            Text(
                stringResource(R.string.home_hello, user?.fullName ?: ""),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(8.dp))
            KherjaMap(pickup = pickup, dropoff = destination)
            Spacer(modifier = Modifier.height(12.dp))
            PlaceCard(stringResource(R.string.ride_pickup), pickup)
            Spacer(modifier = Modifier.height(8.dp))
            PlaceCard(stringResource(R.string.ride_destination), destination)
            Spacer(modifier = Modifier.height(12.dp))
            KherjaButton(
                text = stringResource(R.string.home_book_ride),
                onClick = { nav.navigate(Routes.BOOK_RIDE) }
            )
            Spacer(modifier = Modifier.height(8.dp))
            KherjaButton(
                text = stringResource(R.string.home_goods),
                onClick = { nav.navigate(Routes.GOODS_DELIVERY) }
            )
            Spacer(modifier = Modifier.height(8.dp))
            KherjaButton(
                text = stringResource(R.string.home_offline),
                onClick = { nav.navigate(Routes.OFFLINE_REQUEST) }
            )
            Spacer(modifier = Modifier.height(16.dp))
            Text(stringResource(R.string.home_saved_places), style = MaterialTheme.typography.titleMedium)
            Place.savedPlaces.forEach { place ->
                Text("• ${place.displayName}", modifier = Modifier.padding(vertical = 2.dp))
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                stringResource(R.string.home_nearby_drivers, 3),
                style = MaterialTheme.typography.bodySmall, color = Color.Gray
            )
        }
    }
}

@Composable
private fun BookRideScreen(vm: PassengerViewModel, nav: NavController) {
    val pickup by vm.pickup.collectAsState()
    val destination by vm.destination.collectAsState()
    val vehicleType by vm.vehicleType.collectAsState()
    val estimates by vm.estimates.collectAsState()
    var pickupText by remember { mutableStateOf(pickup.displayName) }
    var destText by remember { mutableStateOf(destination.displayName) }
    var paymentMethod by remember { mutableStateOf(PaymentMethod.CASH) }
    // inDrive-style: the passenger proposes a price (default = the estimate).
    var proposedFare by remember { mutableDoubleStateOf(850.0) }
    val suggestedFare = estimates.firstOrNull { it.vehicleType == vehicleType }?.fareDzd
        ?: if (vehicleType == VehicleType.CAR) 850.0 else 400.0

    LazyColumn(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        item {
            OfflineBanner()
            Text(stringResource(R.string.ride_book_title), style = MaterialTheme.typography.headlineSmall)
            OutlinedTextField(
                value = pickupText,
                onValueChange = {
                    pickupText = it
                    vm.setPickup(Place(addressText = it, latitude = pickup.latitude, longitude = pickup.longitude))
                },
                label = { Text(stringResource(R.string.ride_pickup)) },
                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)
            )
            OutlinedTextField(
                value = destText,
                onValueChange = {
                    destText = it
                    vm.setDestination(Place(addressText = it, latitude = destination.latitude, longitude = destination.longitude))
                },
                label = { Text(stringResource(R.string.ride_destination)) },
                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)
            )
            Text(stringResource(R.string.ride_vehicle), style = MaterialTheme.typography.titleMedium)
            Row {
                FilterChip(
                    selected = vehicleType == VehicleType.CAR,
                    onClick = { vm.setVehicleType(VehicleType.CAR) },
                    label = { Text(stringResource(R.string.vehicle_car)) },
                    modifier = Modifier.padding(end = 8.dp)
                )
                FilterChip(
                    selected = vehicleType == VehicleType.MOTORCYCLE,
                    onClick = { vm.setVehicleType(VehicleType.MOTORCYCLE) },
                    label = { Text(stringResource(R.string.vehicle_motorcycle)) }
                )
            }
            Text(stringResource(R.string.ride_fare), style = MaterialTheme.typography.titleMedium)
            estimates.forEach { FareCard(it, offlineEstimate = true) }
            if (estimates.isEmpty()) {
                Text(stringResource(R.string.common_loading), color = Color.Gray)
            }
            Spacer(modifier = Modifier.height(12.dp))
            ProposedPriceSection(
                suggestedFare = suggestedFare,
                proposedFare = proposedFare,
                onFareChange = { proposedFare = it }
            )
            Spacer(modifier = Modifier.height(12.dp))
            Text(stringResource(R.string.payment_method), style = MaterialTheme.typography.titleMedium)
            Row {
                FilterChip(
                    selected = paymentMethod == PaymentMethod.CASH,
                    onClick = { paymentMethod = PaymentMethod.CASH },
                    label = { Text(stringResource(R.string.payment_cash)) },
                    modifier = Modifier.padding(end = 8.dp)
                )
                FilterChip(
                    selected = paymentMethod == PaymentMethod.DIGITAL,
                    onClick = { paymentMethod = PaymentMethod.DIGITAL },
                    label = { Text(stringResource(R.string.payment_card)) }
                )
            }
            if (paymentMethod == PaymentMethod.DIGITAL) {
                Text(
                    stringResource(R.string.payment_digital_placeholder),
                    style = MaterialTheme.typography.bodySmall, color = Color.Gray
                )
            }
            Spacer(modifier = Modifier.height(16.dp))
            KherjaButton(
                text = stringResource(R.string.ride_confirm),
                onClick = {
                    vm.bookRide(paymentMethod, proposedFare) { nav.navigate(Routes.FINDING_DRIVER) }
                }
            )
        }
    }
}

@Composable
private fun FindingDriverScreen(vm: PassengerViewModel, negotiationVm: NegotiationViewModel, nav: NavController) {
    val ride by vm.currentRide.collectAsState()
    val current = ride
    // Offers are polled in a cancellable loop by FindingDriverNegotiationScreen
    // (every 5s while the screen is shown); there is no one-shot load here.
    if (current != null && current.syncState != SyncState.PENDING_SYNC && current.syncState != SyncState.SYNC_FAILED) {
        FindingDriverNegotiationScreen(
            ride = current,
            negotiationVm = negotiationVm,
            nav = nav,
            onCancel = { vm.cancelRide(); nav.popBackStack() }
        )
        return
    }
    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        OfflineBanner()
        Text(stringResource(R.string.ride_finding_title), style = MaterialTheme.typography.headlineSmall)
        Spacer(modifier = Modifier.height(16.dp))
        when {
            ride == null -> Text(stringResource(R.string.ride_finding_driver))
            ride!!.syncState == SyncState.SYNC_FAILED -> {
                SyncStateBadge(SyncState.SYNC_FAILED)
                Spacer(modifier = Modifier.height(8.dp))
                Text(stringResource(R.string.error_generic), color = Color(0xFF85003F))
                Spacer(modifier = Modifier.height(8.dp))
                KherjaButton(
                    text = stringResource(R.string.common_retry),
                    // Retry with the SAME proposed fare / payment method the
                    // failed booking used — a bare bookRide() would drop the
                    // passenger's proposed price and re-book at server fare.
                    onClick = { vm.bookRide(paymentMethod = current!!.paymentMethod, proposedFare = current!!.proposedFare) }
                )
            }
            ride!!.syncState == SyncState.PENDING_SYNC -> {
                SyncStateBadge(SyncState.PENDING_SYNC)
                Spacer(modifier = Modifier.height(8.dp))
                Text(stringResource(R.string.ride_waiting_sync))
                Text(
                    stringResource(R.string.ride_waiting_sync_detail),
                    style = MaterialTheme.typography.bodySmall, color = Color.Gray
                )
            }
            ride!!.status == RideStatus.MATCHED || ride!!.status == RideStatus.DRIVER_EN_ROUTE -> {
                ride!!.driver?.let { DriverCard(it) }
                Spacer(modifier = Modifier.height(12.dp))
                KherjaButton(
                    text = stringResource(R.string.ride_view_trip),
                    onClick = { nav.navigate(Routes.ACTIVE_TRIP) }
                )
            }
            else -> Text(stringResource(R.string.ride_finding_driver))
        }
        Spacer(modifier = Modifier.height(16.dp))
        KherjaButton(
            text = stringResource(R.string.ride_cancel),
            onClick = { vm.cancelRide(); nav.popBackStack() },
            isDestructive = true
        )
    }
}

@Composable
private fun ActiveTripScreen(vm: PassengerViewModel, nav: NavController) {
    val ride by vm.currentRide.collectAsState()
    val phase by vm.phase.collectAsState()
    val paymentConfirmed by vm.paymentConfirmed.collectAsState()
    var stars by remember { mutableIntStateOf(5) }
    var comment by remember { mutableStateOf("") }
    var paymentFailed by remember { mutableStateOf(false) }
    val scope = androidx.compose.runtime.rememberCoroutineScope()

    // Poll GET /trips/active (then the live ride) every 8s while this screen
    // is shown. The LaunchedEffect's cancellation stops the loop on exit.
    LaunchedEffect(ride?.id) {
        while (true) {
            vm.refreshActiveTrip()
            kotlinx.coroutines.delay(8_000L)
        }
    }

    LazyColumn(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        item {
            OfflineBanner()
            Text(stringResource(R.string.trip_title), style = MaterialTheme.typography.headlineSmall)
            Spacer(modifier = Modifier.height(12.dp))
            KherjaMap(
                pickup = ride?.pickup,
                dropoff = ride?.dropoff,
                driverLatitude = ride?.trip?.driverLatitude,
                driverLongitude = ride?.trip?.driverLongitude
            )
            Spacer(modifier = Modifier.height(12.dp))
            ride?.driver?.let { DriverCard(it) }
                ?: Text(stringResource(R.string.ride_finding_driver), color = Color.Gray)
            Spacer(modifier = Modifier.height(12.dp))
            SosShareRow(ride)
            Spacer(modifier = Modifier.height(12.dp))
            ride?.let {
                Text(
                    "${formatDzd(it.fareDzd)} · ${it.etaMinutes ?: 4} min",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(vertical = 8.dp)
                )
                SyncStateBadge(it.syncState)
            }
            Spacer(modifier = Modifier.height(16.dp))
            if (phase == PassengerViewModel.BookingPhase.PAYMENT || phase == PassengerViewModel.BookingPhase.RATING) {
                Text(stringResource(R.string.payment_title), style = MaterialTheme.typography.titleMedium)
                Text(
                    stringResource(R.string.payment_cash_note),
                    style = MaterialTheme.typography.bodySmall, color = Color.Gray
                )
                Text(
                    stringResource(R.string.payment_digital_placeholder),
                    style = MaterialTheme.typography.bodySmall, color = Color.Gray
                )
                if (!paymentConfirmed) {
                    KherjaButton(
                        text = stringResource(R.string.payment_confirm),
                        // Cash only: creates the payment and confirms the
                        // cash handover server-side. Rating unlocks only on
                        // server confirmation; digital stays "coming soon".
                        onClick = {
                            scope.launch {
                                vm.confirmCashPayment { ok -> paymentFailed = !ok }
                            }
                        }
                    )
                    if (paymentFailed) {
                        Text(
                            stringResource(R.string.error_generic),
                            color = Color.Red,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }
            if (phase == PassengerViewModel.BookingPhase.RATING && paymentConfirmed) {
                Spacer(modifier = Modifier.height(16.dp))
                Text(stringResource(R.string.rating_title), style = MaterialTheme.typography.titleMedium)
                Row {
                    (1..5).forEach { value ->
                        val rateLabel = stringResource(R.string.rating_rate_label, value)
                        androidx.compose.material3.TextButton(
                            onClick = { stars = value },
                            modifier = Modifier.semantics {
                                contentDescription = rateLabel
                            }
                        ) {
                            Text(if (value <= stars) "★" else "☆")
                        }
                    }
                }
                OutlinedTextField(
                    value = comment,
                    onValueChange = { comment = it },
                    label = { Text(stringResource(R.string.rating_comment)) },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))
                KherjaButton(
                    text = stringResource(R.string.rating_submit),
                    onClick = {
                        // Only leave the rating screen when the rating was
                        // actually sent (or queued with a real trip id). If
                        // no trip id could be resolved the screen stays and
                        // shows the error instead of a false "done".
                        vm.submitRating(stars, comment.ifBlank { null }) { ok ->
                            if (ok) {
                                nav.navigate(Routes.PASSENGER_HOME) {
                                    popUpTo(Routes.PASSENGER_HOME) { inclusive = true }
                                }
                            }
                        }
                    }
                )
                val ratingError by vm.errorMessage.collectAsState()
                if (ratingError == "rating_no_trip") {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        stringResource(R.string.rating_no_trip),
                        color = Color.Red,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
            if (phase == PassengerViewModel.BookingPhase.FINDING_DRIVER ||
                phase == PassengerViewModel.BookingPhase.ACTIVE_TRIP
            ) {
                // Demo progression for the offline/DEBUG flow: the driver
                // completes the trip and the rider moves to payment.
                KherjaButton(
                    text = stringResource(R.string.driver_trip_complete),
                    onClick = { vm.setPhase(PassengerViewModel.BookingPhase.PAYMENT) }
                )
            }
        }
    }
}

@Composable
private fun MyRidesScreen(vm: PassengerViewModel, nav: NavController) {
    val history by vm.history.collectAsState(initial = emptyList())
    LazyColumn(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        item {
            OfflineBanner()
            Text(stringResource(R.string.rides_title), style = MaterialTheme.typography.headlineSmall)
            if (history.isEmpty()) {
                Text(stringResource(R.string.rides_empty), color = Color.Gray)
            }
        }
        items(history) { ride ->
            Column(modifier = Modifier.padding(vertical = 8.dp)) {
                Text("${ride.pickupName} → ${ride.destinationName}", style = MaterialTheme.typography.titleSmall)
                Text(
                    "${formatDzd(ride.fareDzd)} · ${ride.vehicleType} · ${stringResource(rideStatusLabelRes(ride.status))}",
                    style = MaterialTheme.typography.bodySmall, color = Color.Gray
                )
                SyncStateBadge(ride.syncState)
            }
        }
    }
}

@Composable
private fun ActivityScreen(passengerVm: PassengerViewModel, parcelVm: ParcelViewModel) {
    val history by passengerVm.history.collectAsState(initial = emptyList())
    val parcels by parcelVm.parcels.collectAsState(initial = emptyList())
    LazyColumn(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        item {
            OfflineBanner()
            Text(stringResource(R.string.activity_title), style = MaterialTheme.typography.headlineSmall)
            Text(stringResource(R.string.activity_rides), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(R.string.rides_empty), color = Color.Gray)
            history.forEach { ride ->
                Text("• ${ride.pickupName} → ${ride.destinationName} — ${formatDzd(ride.fareDzd)}")
            }
            Spacer(modifier = Modifier.height(16.dp))
            Text(stringResource(R.string.activity_parcels), style = MaterialTheme.typography.titleMedium)
            if (parcels.isEmpty()) Text(stringResource(R.string.parcels_empty), color = Color.Gray)
            parcels.forEach { parcel ->
                Text("• ${parcel.recipientName} — ${formatDzd(parcel.priceDzd)} — ${stringResource(parcelStageLabelRes(parcel.stage))}")
            }
        }
    }
}

@Composable
private fun PassengerProfileScreen(appState: AppState, vm: PassengerViewModel, outerNav: NavController) {
    val user = appState.currentUser
    val myRatings by vm.myRatings.collectAsState()
    LaunchedEffect(user?.id) {
        user?.id?.let { vm.loadMyRatings(it) }
    }
    val userRatingLabel = stringResource(R.string.rating_rated_label, "%.1f".format(user?.averageRating ?: 5.0))
    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        OfflineBanner()
        Text(stringResource(R.string.profile_title), style = MaterialTheme.typography.headlineSmall)
        Spacer(modifier = Modifier.height(12.dp))
        Text(user?.fullName ?: "—", style = MaterialTheme.typography.titleLarge)
        Text(user?.phone ?: "—", color = Color.Gray)
        Text(
            "★ ${"%.1f".format(user?.averageRating ?: 5.0)}",
            color = Color.Gray,
            modifier = Modifier.semantics {
                contentDescription = userRatingLabel
            }
        )
        Spacer(modifier = Modifier.height(16.dp))
        if (myRatings.isNotEmpty()) {
            Text(stringResource(R.string.rating_title), style = MaterialTheme.typography.titleMedium)
            myRatings.forEach { rating ->
                val ratingDescription = stringResource(R.string.rating_rated_label, "${rating.stars}")
                Text(
                    "${"★".repeat(rating.stars)}${"☆".repeat((5 - rating.stars).coerceAtLeast(0))}" +
                        (rating.comment?.let { " — $it" } ?: ""),
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier
                        .padding(vertical = 2.dp)
                        .semantics {
                            contentDescription = ratingDescription +
                                (rating.comment?.let { ", $it" } ?: "")
                        }
                )
            }
            Spacer(modifier = Modifier.height(16.dp))
        }
        KherjaButton(
            text = stringResource(R.string.settings_title),
            onClick = { outerNav.navigate(Routes.SETTINGS) }
        )
        Spacer(modifier = Modifier.height(8.dp))
        KherjaButton(
            text = stringResource(R.string.notifications_title),
            onClick = { outerNav.navigate(Routes.NOTIFICATIONS) }
        )
        Spacer(modifier = Modifier.height(8.dp))
        KherjaButton(
            text = stringResource(R.string.profile_support),
            onClick = { outerNav.navigate(Routes.SUPPORT) }
        )
        Spacer(modifier = Modifier.height(8.dp))
        KherjaButton(
            text = stringResource(R.string.settings_sign_out),
            onClick = {
                appState.signOut()
                outerNav.navigate(Routes.AUTH_PHONE) {
                    popUpTo(Routes.PASSENGER_HOME) { inclusive = true }
                }
            },
            isDestructive = true
        )
    }
}
