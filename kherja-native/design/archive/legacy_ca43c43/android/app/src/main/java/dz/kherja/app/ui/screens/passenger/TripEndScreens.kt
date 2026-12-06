package dz.kherja.app.ui.screens.passenger

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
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
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import dz.kherja.app.R
import dz.kherja.app.data.model.PaymentMethod
import dz.kherja.app.data.model.RideRequest
import dz.kherja.app.data.model.tripSummary
import dz.kherja.app.ui.navigation.Routes
import dz.kherja.app.ui.shared.OfflineBanner
import dz.kherja.app.ui.shared.formatDzd
import dz.kherja.app.ui.theme.BubuAppear
import dz.kherja.app.ui.theme.BubuEmptyState
import dz.kherja.app.ui.theme.BubuToast
import dz.kherja.app.ui.theme.CardGap
import dz.kherja.app.ui.theme.KherjaCard
import dz.kherja.app.ui.theme.KherjaPrimaryButton
import dz.kherja.app.ui.theme.KherjaTextButton
import dz.kherja.app.ui.theme.RoyalBlue
import dz.kherja.app.ui.theme.ScreenPadding
import dz.kherja.app.ui.theme.SecondaryGray
import dz.kherja.app.ui.theme.bubuClickable
import dz.kherja.app.ui.theme.rememberReducedMotion
import dz.kherja.app.ui.theme.screenBackground
import dz.kherja.app.ui.viewmodel.PassengerViewModel
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

private const val MAX_COMMENT = 500 // server limit

private fun NavController.finishRide() {
    navigate(Routes.PASSENGER_HOME) {
        popUpTo(Routes.PASSENGER_HOME) { inclusive = true }
    }
}

/** Common frame: scrolling column, offline banner and the no-ride state. */
@Composable
private fun TripEndScaffold(
    vm: PassengerViewModel,
    nav: NavController,
    content: @Composable (RideRequest) -> Unit
) {
    val ride by vm.currentRide.collectAsState()
    LazyColumn(
        modifier = Modifier.fillMaxSize().screenBackground(),
        contentPadding = PaddingValues(ScreenPadding)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(CardGap)) {
                OfflineBanner()
                val current = ride
                if (current == null) {
                    BubuEmptyState(
                        title = stringResource(R.string.match_no_ride_title),
                        hint = stringResource(R.string.match_no_ride_hint),
                        actionText = stringResource(R.string.match_back_home),
                        onAction = { nav.finishRide() }
                    )
                } else {
                    content(current)
                }
            }
        }
    }
}

@Composable
fun TripCompletionScreen(vm: PassengerViewModel, nav: NavController) {
    val phase by vm.phase.collectAsState()
    TripEndScaffold(vm, nav) { ride ->
        val summary = tripSummary(ride)
        SuccessHeader(
            stringResource(R.string.complete_title),
            formatDzd(summary.fareDzd)
        )
        BubuAppear(1) {
            KherjaCard(Modifier.fillMaxWidth()) {
                SummaryRow(stringResource(R.string.complete_from), ride.pickup.displayName)
                SummaryRow(stringResource(R.string.complete_to), ride.dropoff.displayName)
                summary.distanceKm?.let {
                    SummaryRow(
                        stringResource(R.string.complete_distance),
                        stringResource(R.string.complete_km, "%.1f".format(it))
                    )
                }
                summary.completedAt?.let(::localTime)?.let {
                    SummaryRow(stringResource(R.string.complete_time), it)
                }
                ride.driver?.user?.fullName?.takeIf { it.isNotBlank() }?.let {
                    SummaryRow(stringResource(R.string.complete_driver), it)
                }
                SummaryRow(stringResource(R.string.payment_method), paymentLabel(ride.paymentMethod))
            }
        }
        BubuAppear(2) {
            when (phase) {
                PassengerViewModel.BookingPhase.RATING -> KherjaPrimaryButton(
                    text = stringResource(R.string.rating_title),
                    onClick = { nav.navigate(Routes.RIDE_RATING) { launchSingleTop = true } }
                )
                PassengerViewModel.BookingPhase.DONE -> KherjaPrimaryButton(
                    text = stringResource(R.string.match_back_home),
                    onClick = { nav.finishRide() }
                )
                else -> KherjaPrimaryButton(
                    text = stringResource(R.string.complete_continue),
                    onClick = { nav.navigate(Routes.RIDE_PAYMENT) { launchSingleTop = true } }
                )
            }
        }
    }
}

@Composable
fun RidePaymentScreen(vm: PassengerViewModel, nav: NavController) {
    val confirmed by vm.paymentConfirmed.collectAsState()
    val busy by vm.confirmingPayment.collectAsState()
    val paymentError by vm.paymentError.collectAsState()
    var failed by rememberSaveable { mutableStateOf(false) }

    // Moves on only after the server confirmed the payment.
    LaunchedEffect(confirmed) {
        if (confirmed) {
            nav.navigate(Routes.RIDE_RATING) {
                popUpTo(Routes.RIDE_PAYMENT) { inclusive = true }
                launchSingleTop = true
            }
        }
    }

    TripEndScaffold(vm, nav) { ride ->
        Text(stringResource(R.string.payment_title), style = MaterialTheme.typography.headlineSmall)
        BubuAppear {
            KherjaCard(Modifier.fillMaxWidth()) {
                // The server requires the payment to equal the ride fare.
                Text(
                    formatDzd(ride.fareDzd),
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold, color = RoyalBlue
                )
                SummaryRow(stringResource(R.string.payment_method), paymentLabel(ride.paymentMethod))
                Text(
                    stringResource(
                        if (ride.paymentMethod == PaymentMethod.CASH) R.string.payment_cash_note
                        else R.string.payment_digital_placeholder
                    ),
                    style = MaterialTheme.typography.bodySmall, color = SecondaryGray,
                    modifier = Modifier.padding(top = 8.dp)
                )
            }
        }
        if (failed) {
            BubuToast(
                stringResource(
                    when (paymentError) {
                        "payment_rejected" -> R.string.payment_rejected
                        else -> R.string.payment_failed // network / server trouble: retry
                    }
                ),
                isError = true
            )
        }
        if (ride.paymentMethod == PaymentMethod.CASH) {
            KherjaPrimaryButton(
                text = stringResource(if (busy) R.string.common_loading else R.string.payment_confirm),
                enabled = !busy && !confirmed,
                onClick = {
                    failed = false
                    vm.confirmCashPayment { ok -> failed = !ok }
                }
            )
        }
        KherjaTextButton(
            text = stringResource(R.string.match_back_home),
            onClick = { nav.finishRide() },
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
fun RideRatingScreen(vm: PassengerViewModel, nav: NavController) {
    val confirmed by vm.paymentConfirmed.collectAsState()
    val busy by vm.submittingRating.collectAsState()
    val error by vm.errorMessage.collectAsState()
    val alreadyRated by vm.alreadyRated.collectAsState()
    var stars by rememberSaveable { mutableIntStateOf(5) }
    var comment by rememberSaveable { mutableStateOf("") }

    // A reopened completed ride must not offer a second rating.
    LaunchedEffect(confirmed) { if (confirmed) vm.checkAlreadyRated() }

    TripEndScaffold(vm, nav) { ride ->
        Text(stringResource(R.string.rating_title), style = MaterialTheme.typography.headlineSmall)
        ride.driver?.user?.fullName?.takeIf { it.isNotBlank() }?.let {
            Text(it, style = MaterialTheme.typography.bodyLarge, color = SecondaryGray)
        }
        // Rating stays locked until the payment is confirmed.
        if (!confirmed) {
            KherjaPrimaryButton(
                text = stringResource(R.string.complete_continue),
                onClick = { nav.navigate(Routes.RIDE_PAYMENT) { launchSingleTop = true } }
            )
        } else if (alreadyRated) {
            BubuAppear {
                KherjaCard(Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.rating_already), style = MaterialTheme.typography.bodyLarge)
                }
            }
        } else {
            BubuAppear {
                KherjaCard(Modifier.fillMaxWidth()) {
                    StarPicker(stars) { stars = it }
                    OutlinedTextField(
                        value = comment,
                        onValueChange = { comment = it.take(MAX_COMMENT) },
                        label = { Text(stringResource(R.string.rating_comment)) },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
            when (error) {
                "rating_no_trip" -> BubuToast(stringResource(R.string.rating_no_trip), isError = true)
                "rating_queued" -> BubuToast(stringResource(R.string.rating_queued), isError = true)
                "rating_rejected" -> BubuToast(stringResource(R.string.rating_rejected), isError = true)
            }
            KherjaPrimaryButton(
                text = stringResource(if (busy) R.string.common_loading else R.string.rating_submit),
                enabled = !busy,
                onClick = {
                    vm.submitRating(stars, comment.ifBlank { null }) { ok ->
                        if (ok) nav.finishRide()
                    }
                }
            )
        }
        KherjaTextButton(
            text = stringResource(R.string.match_back_home),
            onClick = { nav.finishRide() },
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun SuccessHeader(title: String, amount: String) {
    val reduced = rememberReducedMotion()
    var shown by remember { mutableStateOf(reduced) }
    LaunchedEffect(Unit) { shown = true }
    val scale by animateFloatAsState(
        targetValue = if (shown) 1f else 0.4f,
        animationSpec = if (reduced) tween(0) else spring(dampingRatio = Spring.DampingRatioMediumBouncy),
        label = "success"
    )
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier.size(88.dp)
                .graphicsLayer { scaleX = scale; scaleY = scale }
                .background(RoyalBlue, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Filled.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(48.dp))
        }
        Text(
            title, style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 12.dp)
        )
        Text(
            amount, style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold, color = RoyalBlue
        )
    }
}

@Composable
private fun StarPicker(stars: Int, onSelect: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.Center) {
        (1..5).forEach { value ->
            // stringResource is @Composable: read it outside the semantics lambda.
            val label = stringResource(R.string.rating_rate_label, value)
            val scale by animateFloatAsState(
                targetValue = if (value <= stars) 1.15f else 1f,
                animationSpec = tween(120),
                label = "star$value"
            )
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .graphicsLayer { scaleX = scale; scaleY = scale }
                    .bubuClickable { onSelect(value) }
                    .semantics { contentDescription = label },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    if (value <= stars) "★" else "☆",
                    fontSize = 28.sp,
                    color = if (value <= stars) RoyalBlue else SecondaryGray
                )
            }
        }
    }
}

@Composable
private fun SummaryRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(label, color = SecondaryGray, modifier = Modifier.weight(1f))
        Text(value, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(2f), textAlign = TextAlign.End)
    }
}

@Composable
private fun paymentLabel(method: PaymentMethod): String = stringResource(
    if (method == PaymentMethod.CASH) R.string.payment_cash else R.string.payment_card
)

/** Server ISO time in the device's zone and language; null when unreadable. */
private fun localTime(iso: String): String? = runCatching {
    DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT)
        .withZone(ZoneId.systemDefault())
        .format(Instant.parse(iso))
}.getOrNull()
