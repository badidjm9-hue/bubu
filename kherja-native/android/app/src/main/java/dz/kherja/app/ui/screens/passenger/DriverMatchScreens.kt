package dz.kherja.app.ui.screens.passenger

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import dz.kherja.app.R
import dz.kherja.app.data.model.DriverDetails
import dz.kherja.app.data.model.RideRequest
import dz.kherja.app.data.model.RideStage
import dz.kherja.app.data.model.RideStatus
import dz.kherja.app.data.model.SyncState
import dz.kherja.app.data.model.driverDetails
import dz.kherja.app.data.model.rideStage
import dz.kherja.app.ui.navigation.Routes
import dz.kherja.app.ui.shared.KherjaMap
import dz.kherja.app.ui.shared.OfflineBanner
import dz.kherja.app.ui.shared.SosShareRow
import dz.kherja.app.ui.shared.formatDzd
import dz.kherja.app.ui.shared.hasGoogleMapsApiKey
import dz.kherja.app.ui.shared.rideStatusLabelRes
import dz.kherja.app.ui.theme.BubuAppear
import dz.kherja.app.ui.theme.BubuConfirmDialog
import dz.kherja.app.ui.theme.BubuEmptyState
import dz.kherja.app.ui.theme.BubuLoadingState
import dz.kherja.app.ui.theme.BubuPulseAvatar
import dz.kherja.app.ui.theme.BubuStepBar
import dz.kherja.app.ui.theme.BubuToast
import dz.kherja.app.ui.theme.CardGap
import dz.kherja.app.ui.theme.KherjaAvatar
import dz.kherja.app.ui.theme.KherjaCard
import dz.kherja.app.ui.theme.KherjaDestructiveTextButton
import dz.kherja.app.ui.theme.KherjaPrimaryButton
import dz.kherja.app.ui.theme.KherjaSecondaryButton
import dz.kherja.app.ui.theme.RoyalBlue
import dz.kherja.app.ui.theme.ScreenPadding
import dz.kherja.app.ui.theme.SecondaryGray
import dz.kherja.app.ui.theme.rememberReducedMotion
import dz.kherja.app.ui.theme.screenBackground
import dz.kherja.app.ui.viewmodel.PassengerViewModel
import kotlinx.coroutines.delay

private const val REFRESH_MS = 5_000L

private fun NavController.openRideScreen(route: String) {
    navigate(route) {
        popUpTo(Routes.PASSENGER_HOME) { inclusive = false }
        launchSingleTop = true
    }
}

private fun NavController.goHome() {
    popBackStack(Routes.PASSENGER_HOME, inclusive = false)
}

/** Moves to the screen that matches the ride's server status. */
@Composable
fun FollowRideStage(ride: RideRequest?, currentRoute: String, nav: NavController) {
    val target = ride
        ?.takeIf { it.syncState == SyncState.CONFIRMED_ONLINE }
        ?.let { Routes.forRide(it.status) }
    val ended = ride?.status == RideStatus.CANCELLED || ride?.status == RideStatus.NO_DRIVER_FOUND
    LaunchedEffect(target) {
        // Ended rides are explained on the screen the rider is already on.
        if (!ended && target != null && target != currentRoute) nav.openRideScreen(target)
    }
}

/** Cancelled / no-driver state with the way back. */
@Composable
fun RideEndedState(status: RideStatus, nav: NavController) {
    Column(
        modifier = Modifier.fillMaxSize().screenBackground().padding(ScreenPadding),
        verticalArrangement = Arrangement.Center
    ) {
        BubuAppear {
            BubuEmptyState(
                title = stringResource(rideStatusLabelRes(status)),
                hint = stringResource(R.string.match_ended_hint),
                actionText = stringResource(R.string.match_back_home),
                onAction = { nav.goHome() }
            )
        }
    }
}

/** Home shortcut back to a ride that is still running or awaiting payment. */
@Composable
fun CurrentRideBanner(vm: PassengerViewModel, nav: NavController) {
    val ride by vm.currentRide.collectAsState()
    val phase by vm.phase.collectAsState()
    val current = ride ?: return
    val stage = rideStage(current.status)
    if (stage == RideStage.CANCELLED || stage == RideStage.NO_DRIVER) return
    if (stage == RideStage.COMPLETED && phase == PassengerViewModel.BookingPhase.DONE) return
    Column(Modifier.padding(bottom = CardGap)) {
        KherjaPrimaryButton(
            text = stringResource(R.string.match_resume, stringResource(rideStatusLabelRes(current.status))),
            onClick = { nav.openRideScreen(Routes.forRide(current.status)) },
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
fun DriverFoundScreen(vm: PassengerViewModel, nav: NavController) =
    AssignedRideScreen(vm, nav, Routes.DRIVER_FOUND)

@Composable
fun DriverArrivalScreen(vm: PassengerViewModel, nav: NavController) =
    AssignedRideScreen(vm, nav, Routes.DRIVER_ARRIVAL)

/** Shared body of Driver Found and Driver Arrival; they differ in the header. */
@Composable
private fun AssignedRideScreen(vm: PassengerViewModel, nav: NavController, route: String) {
    val ride by vm.currentRide.collectAsState()
    val stale by vm.rideRefreshFailed.collectAsState()
    var firstLoadDone by remember { mutableStateOf(false) }
    var confirmCancel by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        while (true) {
            if (vm.currentRide.value == null) vm.refreshActiveTrip() else vm.refreshCurrentRide()
            delay(REFRESH_MS)
            firstLoadDone = true
        }
    }
    FollowRideStage(ride, route, nav)

    val current = ride
    if (current == null) {
        Column(Modifier.fillMaxSize().screenBackground().padding(ScreenPadding)) {
            OfflineBanner()
            if (!firstLoadDone) {
                BubuLoadingState(message = stringResource(R.string.common_loading))
            } else {
                BubuEmptyState(
                    title = stringResource(R.string.match_no_ride_title),
                    hint = stringResource(R.string.match_no_ride_hint),
                    actionText = stringResource(R.string.match_back_home),
                    onAction = { nav.goHome() }
                )
            }
        }
        return
    }
    if (current.status == RideStatus.CANCELLED || current.status == RideStatus.NO_DRIVER_FOUND) {
        RideEndedState(current.status, nav)
        return
    }

    val arrived = route == Routes.DRIVER_ARRIVAL
    val driver = driverDetails(current)

    LazyColumn(
        modifier = Modifier.fillMaxSize().screenBackground(),
        contentPadding = PaddingValues(ScreenPadding),
        verticalArrangement = Arrangement.spacedBy(CardGap)
    ) {
        item {
            Column {
                OfflineBanner()
                if (stale) BubuToast(stringResource(R.string.match_stale), isError = true)
            }
        }
        item { StatusHeader(current.status, arrived) }
        item {
            BubuStepBar(
                step = when (current.status) {
                    RideStatus.DRIVER_EN_ROUTE -> 2
                    RideStatus.ARRIVED -> 3
                    else -> 1
                },
                total = 4
            )
        }
        item {
            BubuAppear(1) {
                if (driver == null) {
                    KherjaCard(Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.match_driver_unavailable), color = SecondaryGray)
                    }
                } else {
                    DriverDetailsCard(driver)
                }
            }
        }
        if (driver != null) {
            item { BubuAppear(2) { DriverLocationCard(current, driver) } }
        }
        item {
            BubuAppear(3) {
                KherjaCard(Modifier.fillMaxWidth()) {
                    Text(formatDzd(current.fareDzd), style = MaterialTheme.typography.titleLarge)
                    Text(
                        "${current.pickup.displayName} → ${current.dropoff.displayName}",
                        style = MaterialTheme.typography.bodyMedium, color = SecondaryGray
                    )
                }
            }
        }
        item { SosShareRow(current) }
        item {
            KherjaDestructiveTextButton(
                text = stringResource(R.string.ride_cancel),
                onClick = { confirmCancel = true },
                modifier = Modifier.fillMaxWidth()
            )
        }
    }

    if (confirmCancel) {
        BubuConfirmDialog(
            title = stringResource(R.string.ride_cancel),
            // Offline the repository queues the cancellation; say so.
            message = stringResource(
                if (stale) R.string.match_cancel_queued else R.string.match_cancel_confirm
            ),
            confirmText = stringResource(R.string.ride_cancel),
            dismissText = stringResource(R.string.match_keep_ride),
            onConfirm = {
                confirmCancel = false
                vm.cancelRide()
                nav.goHome()
            },
            onDismiss = { confirmCancel = false },
            destructive = true
        )
    }
}

/** Pulsing badge plus the live status line; arrival springs in with a haptic. */
@Composable
private fun StatusHeader(status: RideStatus, arrived: Boolean) {
    val reduced = rememberReducedMotion()
    val haptic = LocalHapticFeedback.current
    var shown by remember { mutableStateOf(reduced) }
    var buzzed by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        shown = true
        if (arrived && !buzzed) {
            buzzed = true
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        }
    }
    val scale by animateFloatAsState(
        targetValue = if (shown) 1f else 0.4f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessLow),
        label = "badge"
    )
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        BubuPulseAvatar(size = 80.dp) {
            Box(
                Modifier
                    .fillMaxSize()
                    .graphicsLayer { scaleX = scale; scaleY = scale }
                    .background(RoyalBlue, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    if (arrived) Icons.Filled.LocationOn else Icons.Filled.Check,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(40.dp)
                )
            }
        }
        Text(
            stringResource(if (arrived) R.string.match_arrived_title else R.string.match_found_title),
            style = MaterialTheme.typography.headlineSmall,
            textAlign = TextAlign.Center
        )
        AnimatedContent(
            targetState = status,
            transitionSpec = {
                val ms = if (reduced) 0 else 250
                (fadeIn(tween(ms)) + slideInVertically(tween(ms)) { it / 2 }) togetherWith fadeOut(tween(ms))
            },
            label = "status"
        ) {
            Text(
                stringResource(rideStatusLabelRes(it)),
                style = MaterialTheme.typography.titleMedium, color = SecondaryGray
            )
        }
        if (arrived) {
            Text(
                stringResource(R.string.match_arrived_hint),
                style = MaterialTheme.typography.bodyMedium, color = SecondaryGray,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun DriverDetailsCard(driver: DriverDetails) {
    val context = LocalContext.current
    var contactFailed by remember { mutableStateOf(false) }
    val missing = stringResource(R.string.match_not_provided)
    KherjaCard(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (driver.name != null) KherjaAvatar(driver.name)
            else Icon(Icons.Filled.DirectionsCar, contentDescription = null, tint = RoyalBlue)
            Column(Modifier.padding(start = 12.dp)) {
                Text(
                    driver.name ?: stringResource(R.string.match_name_unavailable),
                    style = MaterialTheme.typography.titleMedium
                )
                Text(
                    driver.rating?.let {
                        stringResource(R.string.match_rating, "%.1f".format(it), driver.ratingsCount)
                    } ?: stringResource(R.string.match_no_rating),
                    style = MaterialTheme.typography.bodySmall, color = SecondaryGray
                )
            }
        }
        DetailRow(
            stringResource(R.string.match_vehicle),
            listOfNotNull(driver.vehicle, driver.color).joinToString(" · ").ifEmpty { missing }
        )
        DetailRow(stringResource(R.string.match_plate), driver.plate ?: missing)
        val phone = driver.phone
        if (phone != null) {
            Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                KherjaPrimaryButton(
                    text = stringResource(R.string.match_call),
                    onClick = { contactFailed = !context.open(Intent.ACTION_DIAL, "tel:" + Uri.encode(phone, "+")) },
                    modifier = Modifier.weight(1f)
                )
                KherjaSecondaryButton(
                    text = stringResource(R.string.match_message),
                    onClick = { contactFailed = !context.open(Intent.ACTION_SENDTO, "smsto:" + Uri.encode(phone, "+")) },
                    modifier = Modifier.weight(1f)
                )
            }
        }
        if (contactFailed) {
            Text(
                stringResource(R.string.match_no_app),
                style = MaterialTheme.typography.bodySmall, color = SecondaryGray
            )
        }
    }
}

@Composable
private fun DetailRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(top = 8.dp)) {
        Text(label, color = SecondaryGray, modifier = Modifier.weight(1f))
        Text(value, style = MaterialTheme.typography.titleSmall)
    }
}

/** The driver's position only when the server sent one; never a placeholder route. */
@Composable
private fun DriverLocationCard(ride: RideRequest, driver: DriverDetails) {
    val context = LocalContext.current
    val hasKey = remember { hasGoogleMapsApiKey(context) }
    var openFailed by remember { mutableStateOf(false) }
    val lat = driver.latitude
    val lng = driver.longitude
    KherjaCard(Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.match_location_title), style = MaterialTheme.typography.titleSmall)
        if (lat == null || lng == null) {
            Text(stringResource(R.string.match_location_unavailable), color = SecondaryGray)
        } else {
            if (hasKey) {
                KherjaMap(pickup = ride.pickup, driverLatitude = lat, driverLongitude = lng)
            }
            KherjaSecondaryButton(
                text = stringResource(R.string.match_open_map),
                onClick = { openFailed = !context.open(Intent.ACTION_VIEW, "geo:$lat,$lng?q=$lat,$lng") },
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
            )
            if (openFailed) {
                Text(stringResource(R.string.match_no_app), color = SecondaryGray)
            }
        }
    }
}

/** Starts an external app; false when the device has none for this action. */
private fun Context.open(action: String, uri: String): Boolean = try {
    startActivity(Intent(action, Uri.parse(uri)))
    true
} catch (e: android.content.ActivityNotFoundException) {
    false
}
