package dz.kherja.app.ui.screens.driver

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.navigation.NavController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import dz.kherja.app.R
import dz.kherja.app.data.model.DocumentType
import dz.kherja.app.data.model.DriverApprovalStatus
import dz.kherja.app.data.model.TripStatus
import dz.kherja.app.data.model.VehicleInput
import dz.kherja.app.data.model.VehicleType
import dz.kherja.app.ui.navigation.AppState
import dz.kherja.app.ui.navigation.DeepLink
import dz.kherja.app.ui.navigation.Routes
import dz.kherja.app.ui.shared.KherjaButton
import dz.kherja.app.ui.shared.formatDzd
import dz.kherja.app.ui.shared.KherjaMap
import dz.kherja.app.ui.shared.OfflineBanner
import dz.kherja.app.ui.viewmodel.DriverViewModel
import dz.kherja.app.ui.viewmodel.SettingsViewModel
import kotlinx.coroutines.launch

/**
 * Driver flow: Dashboard → Requests → ActiveTrip → Earnings, plus Profile,
 * registration and document upload. Mirrors the iOS driver screens
 * (D-01..D-11).
 */
@Composable
fun DriverFlow(
    appState: AppState,
    driverVm: DriverViewModel,
    settingsVm: SettingsViewModel,
    navController: NavController
) {
    val innerNav = rememberNavController()
    // Deep-link routing (Phase 5): the RootScreen navigates to this flow
    // first; the link is consumed here. Ride → Active Trip tab, parcel →
    // Requests tab (which lists parcel requests). The ride id is carried
    // on the link; the tab shows the driver's accepted trip, if any.
    val pendingLink = appState.pendingDeepLink
    LaunchedEffect(pendingLink) {
        when (pendingLink) {
            is DeepLink.Ride -> {
                appState.consumeDeepLink()
                innerNav.navigate(Routes.DRIVER_ACTIVE_TRIP) { launchSingleTop = true }
            }
            is DeepLink.Parcel -> {
                appState.consumeDeepLink()
                innerNav.navigate(Routes.DRIVER_REQUESTS) { launchSingleTop = true }
            }
            else -> Unit
        }
    }
    val tabs = listOf(
        Routes.DRIVER_DASHBOARD to R.string.tab_dashboard,
        Routes.DRIVER_REQUESTS to R.string.tab_requests,
        Routes.DRIVER_ACTIVE_TRIP to R.string.tab_active_trip,
        Routes.DRIVER_EARNINGS to R.string.tab_earnings,
        Routes.DRIVER_PROFILE to R.string.tab_profile
    )
    Scaffold(
        bottomBar = {
            NavigationBar {
                tabs.forEach { (route, labelRes) ->
                    NavigationBarItem(
                        selected = false,
                        onClick = {
                            innerNav.navigate(route) {
                                popUpTo(Routes.DRIVER_DASHBOARD) { inclusive = false }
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
            startDestination = Routes.DRIVER_DASHBOARD,
            modifier = Modifier.padding(padding)
        ) {
            composable(Routes.DRIVER_DASHBOARD) {
                DriverDashboardScreen(appState, driverVm, innerNav)
            }
            composable(Routes.DRIVER_REQUESTS) {
                DriverRequestsScreen(driverVm)
            }
            composable(Routes.DRIVER_ACTIVE_TRIP) {
                DriverActiveTripScreen(driverVm)
            }
            composable(Routes.DRIVER_EARNINGS) {
                DriverEarningsScreen(driverVm)
            }
            composable(Routes.DRIVER_PROFILE) {
                DriverProfileScreen(appState, driverVm, navController)
            }
        }
    }
}

@Composable
private fun DriverDashboardScreen(appState: AppState, vm: DriverViewModel, nav: NavController) {
    val context = LocalContext.current
    val isOnline by vm.isOnline.collectAsState()
    val driver by vm.driver.collectAsState()
    val approval by vm.approvalStatus.collectAsState()
    val earnings by vm.earnings.collectAsState()
    val onlineError by vm.onlineError.collectAsState()

    // Location permission: requested when the driver tries to go online
    // (runtime permission — the manifest declaration alone is not enough).
    // Granted → go online and start live location updates.
    val locationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { granted ->
        val fine = granted[Manifest.permission.ACCESS_FINE_LOCATION] == true
        val coarse = granted[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (fine || coarse) vm.toggleOnline()
    }
    fun hasLocationPermission(): Boolean =
        ContextCompat.checkSelfPermission(
            context, Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(
                context, Manifest.permission.ACCESS_COARSE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED

    LaunchedEffect(Unit) { vm.refresh() }
    LazyColumn(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        item {
            OfflineBanner()
            Text(stringResource(R.string.driver_dashboard_title), style = MaterialTheme.typography.headlineSmall)
            Text(
                appState.currentUser?.fullName ?: driver?.user?.fullName ?: "—",
                style = MaterialTheme.typography.titleLarge
            )
            val approvalRes = when (approval) {
                DriverApprovalStatus.APPROVED -> R.string.driver_approval_approved
                DriverApprovalStatus.UNDER_REVIEW -> R.string.driver_approval_under_review
                DriverApprovalStatus.REJECTED -> R.string.driver_approval_rejected
                DriverApprovalStatus.SUSPENDED -> R.string.driver_approval_suspended
                DriverApprovalStatus.PENDING_DOCUMENTS -> R.string.driver_approval_pending_documents
            }
            Text(stringResource(R.string.driver_approval_title, stringResource(approvalRes)))
            Spacer(modifier = Modifier.height(12.dp))
            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                Text(
                    stringResource(if (isOnline) R.string.driver_online else R.string.driver_offline_note),
                    modifier = Modifier.weight(1f)
                )
                val onlineToggleLabel = stringResource(
                    if (isOnline) R.string.driver_go_offline else R.string.driver_go_online
                )
                Switch(
                    checked = isOnline,
                    onCheckedChange = {
                        // Going online needs location permission first; the
                        // approval gate itself lives in DriverViewModel.
                        if (!isOnline && !hasLocationPermission()) {
                            locationPermissionLauncher.launch(
                                arrayOf(
                                    Manifest.permission.ACCESS_FINE_LOCATION,
                                    Manifest.permission.ACCESS_COARSE_LOCATION
                                )
                            )
                        } else {
                            vm.toggleOnline()
                        }
                    },
                    modifier = Modifier.semantics {
                        contentDescription = onlineToggleLabel
                    }
                )
            }
            if (onlineError == "approval_blocked") {
                Text(
                    stringResource(R.string.driver_online_blocked),
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFF85003F),
                    modifier = Modifier.padding(top = 4.dp)
                )
            }
            if (!isOnline) {
                Text(
                    stringResource(R.string.driver_offline_note),
                    style = MaterialTheme.typography.bodySmall, color = Color.Gray
                )
            }
            Spacer(modifier = Modifier.height(12.dp))
            KherjaMap()
            Spacer(modifier = Modifier.height(12.dp))
            Text(stringResource(R.string.driver_today), style = MaterialTheme.typography.titleMedium)
            Text(
                stringResource(R.string.driver_trips, earnings?.tripsCount ?: 0),
                style = MaterialTheme.typography.bodyMedium
            )
            Text(
                "${formatDzd(earnings?.netDzd ?: 0.0)}",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(12.dp))
            KherjaButton(
                text = stringResource(R.string.driver_documents_title),
                onClick = { nav.navigate(Routes.DRIVER_DOCUMENTS) }
            )
        }
    }
}

@Composable
private fun DriverRequestsScreen(vm: DriverViewModel) {
    val requests by vm.requests.collectAsState()
    LazyColumn(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        item {
            OfflineBanner()
            Text(stringResource(R.string.driver_requests_title), style = MaterialTheme.typography.headlineSmall)
            if (requests.isEmpty()) {
                Text(stringResource(R.string.driver_requests_empty), color = Color.Gray)
            }
        }
        items(requests) { request ->
            var counterText by remember { mutableStateOf("") }
            var counterSent by remember { mutableStateOf(false) }
            Column(modifier = Modifier.padding(vertical = 8.dp)) {
                val ride = request.ride
                val parcel = request.parcel
                Text(
                    when {
                        ride != null -> "${ride.pickup.displayName} → ${ride.dropoff.displayName}"
                        parcel != null -> "${parcel.pickup.displayName} → ${parcel.dropoff.displayName}"
                        else -> request.kind
                    },
                    style = MaterialTheme.typography.titleSmall
                )
                ride?.let { Text("${formatDzd(it.fareDzd)} · ${it.vehicleType}", color = Color.Gray) }
                parcel?.let { Text("${formatDzd(it.priceDzd)} · ${it.recipientName}", color = Color.Gray) }
                request.distanceToPickupKm?.let {
                    Text(stringResource(R.string.ride_distance, "%.1f".format(it)))
                }
                Row {
                    KherjaButton(
                        text = stringResource(R.string.driver_requests_accept),
                        onClick = { vm.accept(request) },
                        modifier = Modifier.weight(1f).padding(end = 4.dp)
                    )
                    KherjaButton(
                        text = stringResource(R.string.driver_requests_decline),
                        onClick = { vm.decline(request) },
                        modifier = Modifier.weight(1f).padding(start = 4.dp),
                        isDestructive = true
                    )
                }
                // inDrive-style: the passenger proposed a price — accept it
                // as-is, or counter with the driver's own price.
                ride?.let { r ->
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(stringResource(R.string.driver_counter_title), style = MaterialTheme.typography.titleSmall)
                    Text(
                        stringResource(R.string.driver_counter_hint, r.fareDzd.toInt()),
                        style = MaterialTheme.typography.bodySmall, color = Color.Gray
                    )
                    Text(
                        stringResource(R.string.driver_offer_note),
                        style = MaterialTheme.typography.bodySmall, color = Color.Gray
                    )
                    OutlinedTextField(
                        value = counterText,
                        onValueChange = { counterText = it },
                        label = { Text(stringResource(R.string.negotiation_your_counter)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
                    )
                    KherjaButton(
                        text = stringResource(R.string.driver_counter_send),
                        onClick = {
                            counterText.toDoubleOrNull()?.let { fare ->
                                vm.counterOffer(r.id, fare) { counterSent = it }
                            }
                        },
                        enabled = counterText.toDoubleOrNull()?.let { it > 0 } ?: false
                    )
                    if (counterSent) {
                        Text(stringResource(R.string.negotiation_offer_sent), color = Color.Gray)
                    }
                }
            }
        }
    }
}

@Composable
private fun DriverActiveTripScreen(vm: DriverViewModel) {
    val trip by vm.activeTrip.collectAsState()
    val ride by vm.activeRide.collectAsState()
    val tripError by vm.tripError.collectAsState()
    // Scrollable: map + buttons overflow small screens at large font sizes.
    Column(modifier = Modifier.fillMaxSize().padding(16.dp).verticalScroll(rememberScrollState())) {
        OfflineBanner()
        Text(stringResource(R.string.driver_trip_title), style = MaterialTheme.typography.headlineSmall)
        if (trip == null || ride == null) {
            Text(stringResource(R.string.driver_trip_none), color = Color.Gray)
            return
        }
        KherjaMap(
            pickup = ride?.pickup,
            dropoff = ride?.dropoff,
            driverLatitude = trip?.driverLatitude,
            driverLongitude = trip?.driverLongitude
        )
        Spacer(modifier = Modifier.height(12.dp))
        Text("${ride!!.pickup.displayName} → ${ride!!.dropoff.displayName}", style = MaterialTheme.typography.titleMedium)
        Text("${formatDzd(ride!!.fareDzd)}", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Spacer(modifier = Modifier.height(12.dp))
        if (tripError != null) {
            Text(stringResource(R.string.driver_trip_advance_failed), color = Color(0xFF85003F))
            Spacer(modifier = Modifier.height(8.dp))
        }
        KherjaButton(
            text = stringResource(R.string.driver_trip_start),
            onClick = { vm.advanceTrip(TripStatus.IN_PROGRESS) }
        )
        Spacer(modifier = Modifier.height(8.dp))
        KherjaButton(
            text = stringResource(R.string.driver_trip_arrived),
            onClick = { vm.advanceTrip(TripStatus.ARRIVED) }
        )
        Spacer(modifier = Modifier.height(8.dp))
        KherjaButton(
            text = stringResource(R.string.driver_trip_complete_cash),
            onClick = { vm.completeTrip() }
        )
    }
}

@Composable
private fun DriverEarningsScreen(vm: DriverViewModel) {
    val earnings by vm.earnings.collectAsState()
    val scope = rememberCoroutineScope()
    var withdrawAmount by remember { mutableStateOf("") }
    var withdrawDone by remember { mutableStateOf(false) }
    LazyColumn(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        item {
            OfflineBanner()
            Text(stringResource(R.string.earnings_title), style = MaterialTheme.typography.headlineSmall)
            Text(stringResource(R.string.earnings_week), style = MaterialTheme.typography.titleMedium)
            Text(
                stringResource(R.string.earnings_gross, (earnings?.grossDzd ?: 0.0).toInt()),
                style = MaterialTheme.typography.bodyLarge
            )
            Text(
                stringResource(R.string.earnings_commission, (earnings?.commissionDzd ?: 0.0).toInt()),
                style = MaterialTheme.typography.bodyLarge
            )
            Text(
                stringResource(R.string.earnings_net, (earnings?.netDzd ?: 0.0).toInt()),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold
            )
            Text(stringResource(R.string.earnings_offline_cached), style = MaterialTheme.typography.bodySmall, color = Color.Gray)
            Spacer(modifier = Modifier.height(16.dp))
            Text(stringResource(R.string.earnings_withdraw), style = MaterialTheme.typography.titleMedium)
            OutlinedTextField(
                value = withdrawAmount,
                onValueChange = { withdrawAmount = it.filter { c -> c.isDigit() } },
                label = { Text(stringResource(R.string.earnings_withdraw_amount)) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)
            )
            KherjaButton(
                text = stringResource(R.string.earnings_withdraw),
                onClick = {
                    scope.launch {
                        val amount = withdrawAmount.toDoubleOrNull() ?: 0.0
                        val result = vm.requestWithdrawal(amount, "ccp", null)
                        withdrawDone = result != null
                    }
                },
                enabled = (withdrawAmount.toDoubleOrNull() ?: 0.0) > 0
            )
            if (withdrawDone) Text(stringResource(R.string.earnings_withdraw_done))
            earnings?.trips?.forEach { trip ->
                Text("• ${trip.date} — ${formatDzd(trip.fareDzd)}", modifier = Modifier.padding(vertical = 2.dp))
            }
        }
    }
}

@Composable
private fun DriverProfileScreen(appState: AppState, vm: DriverViewModel, outerNav: NavController) {
    val driver by vm.driver.collectAsState()
    val ratings by vm.driverRatings.collectAsState()
    LaunchedEffect(driver?.id, driver?.userId) {
        vm.loadDriverRatings()
    }
    val ratingLabel = stringResource(R.string.rating_rated_label, "%.1f".format(driver?.averageRating ?: 0.0))
    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        OfflineBanner()
        Text(stringResource(R.string.profile_title), style = MaterialTheme.typography.headlineSmall)
        Text(driver?.user?.fullName ?: appState.currentUser?.fullName ?: "—", style = MaterialTheme.typography.titleLarge)
        Text(driver?.vehicle?.displayName ?: "—", color = Color.Gray)
        Text(driver?.vehicle?.plateNumber ?: "", color = Color.Gray)
        Text(
            "★ ${"%.1f".format(driver?.averageRating ?: 0.0)} · ${stringResource(R.string.driver_trips, driver?.totalTrips ?: 0)}",
            modifier = Modifier.semantics {
                contentDescription = ratingLabel
            }
        )
        if (ratings.isNotEmpty()) {
            Spacer(modifier = Modifier.height(12.dp))
            Text(stringResource(R.string.rating_title), style = MaterialTheme.typography.titleMedium)
            ratings.forEach { rating ->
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
        }
        Spacer(modifier = Modifier.height(16.dp))
        KherjaButton(
            text = stringResource(R.string.settings_title),
            onClick = { outerNav.navigate(Routes.SETTINGS) }
        )
        Spacer(modifier = Modifier.height(8.dp))
        KherjaButton(
            text = stringResource(R.string.driver_documents_title),
            onClick = { outerNav.navigate(Routes.DRIVER_DOCUMENTS) }
        )
        Spacer(modifier = Modifier.height(8.dp))
        KherjaButton(
            text = stringResource(R.string.settings_sign_out),
            onClick = {
                appState.signOut()
                outerNav.navigate(Routes.AUTH_PHONE) { popUpTo(Routes.DRIVER_DASHBOARD) { inclusive = true } }
            },
            isDestructive = true
        )
    }
}

/** Driver registration (mirrors iOS DriverRegisterView). */
@Composable
fun DriverRegisterScreen(vm: DriverViewModel, navController: NavController) {
    val done by vm.registrationDone.collectAsState()
    // Blank by default: no invented demo vehicle is ever prefilled.
    var make by remember { mutableStateOf("") }
    var model by remember { mutableStateOf("") }
    var year by remember { mutableStateOf("") }
    var color by remember { mutableStateOf("") }
    var plate by remember { mutableStateOf("") }
    var type by remember { mutableStateOf(VehicleType.CAR) }

    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        OfflineBanner()
        Text(stringResource(R.string.driver_register_title), style = MaterialTheme.typography.headlineSmall)
        if (done) {
            Text(stringResource(R.string.driver_register_done))
            KherjaButton(
                text = stringResource(R.string.driver_documents_title),
                onClick = { navController.navigate(Routes.DRIVER_DOCUMENTS) }
            )
            return
        }
        Row {
            FilterChip(
                selected = type == VehicleType.CAR,
                onClick = { type = VehicleType.CAR },
                label = { Text(stringResource(R.string.vehicle_car)) },
                modifier = Modifier.padding(end = 8.dp)
            )
            FilterChip(
                selected = type == VehicleType.MOTORCYCLE,
                onClick = { type = VehicleType.MOTORCYCLE },
                label = { Text(stringResource(R.string.vehicle_motorcycle)) }
            )
        }
        OutlinedTextField(value = make, onValueChange = { make = it }, label = { Text(stringResource(R.string.driver_vehicle_make)) }, modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp))
        OutlinedTextField(value = model, onValueChange = { model = it }, label = { Text(stringResource(R.string.driver_vehicle_model)) }, modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp))
        OutlinedTextField(value = year, onValueChange = { year = it.filter { c -> c.isDigit() }.take(4) }, label = { Text(stringResource(R.string.driver_vehicle_year)) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp))
        OutlinedTextField(value = color, onValueChange = { color = it }, label = { Text(stringResource(R.string.driver_vehicle_color)) }, modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp))
        OutlinedTextField(value = plate, onValueChange = { plate = it }, label = { Text(stringResource(R.string.driver_vehicle_plate)) }, modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp))
        Spacer(modifier = Modifier.height(12.dp))
        KherjaButton(
            text = stringResource(R.string.driver_register_submit),
            onClick = {
                vm.register(
                    VehicleInput(
                        type = type, make = make, model = model,
                        year = year.toIntOrNull(), color = color.ifBlank { null },
                        plateNumber = plate.ifBlank { null }
                    )
                )
            },
            enabled = make.isNotBlank() && model.isNotBlank()
        )
    }
}

/** Document upload (mirrors iOS DriverDocumentsView). */
@Composable
fun DriverDocumentsScreen(vm: DriverViewModel) {
    val scope = rememberCoroutineScope()
    var selectedType by remember { mutableStateOf(DocumentType.NATIONAL_ID) }
    var uploadResult by remember { mutableStateOf<String?>(null) }
    var documents by remember { mutableStateOf<List<dz.kherja.app.data.model.Document>>(emptyList()) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                val ok = vm.uploadDocument(selectedType, uri)
                uploadResult = if (ok) "uploaded" else "failed"
                documents = vm.listDocuments()
            }
        }
    }

    LazyColumn(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        item {
            OfflineBanner()
            Text(stringResource(R.string.driver_documents_title), style = MaterialTheme.typography.headlineSmall)
            Text(
                stringResource(R.string.driver_documents_offline),
                style = MaterialTheme.typography.bodySmall, color = Color.Gray
            )
            Spacer(modifier = Modifier.height(12.dp))
            Text(stringResource(R.string.driver_documents_kind), style = MaterialTheme.typography.titleMedium)
            DocumentType.entries.forEach { type ->
                val labelRes = when (type) {
                    DocumentType.NATIONAL_ID -> R.string.driver_doc_national_id
                    DocumentType.DRIVING_LICENCE -> R.string.driver_doc_driving_licence
                    DocumentType.VEHICLE_REGISTRATION -> R.string.driver_doc_vehicle_registration
                    DocumentType.INSURANCE -> R.string.driver_doc_insurance
                    DocumentType.PROFILE_PHOTO -> R.string.driver_doc_profile_photo
                }
                FilterChip(
                    selected = selectedType == type,
                    onClick = { selectedType = type },
                    label = { Text(stringResource(labelRes)) },
                    modifier = Modifier.padding(end = 8.dp, bottom = 4.dp)
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            KherjaButton(
                text = stringResource(R.string.driver_documents_upload),
                onClick = { picker.launch("image/*") }
            )
            when (uploadResult) {
                "uploaded" -> Text(stringResource(R.string.driver_documents_uploaded))
                "failed" -> Text(stringResource(R.string.driver_documents_failed), color = Color(0xFF85003F))
                else -> Unit
            }
            Spacer(modifier = Modifier.height(12.dp))
            documents.forEach { doc ->
                Text("• ${doc.type} — ${doc.status}")
            }
        }
    }
}
