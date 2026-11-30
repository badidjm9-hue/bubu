package dz.kherja.app.ui.screens.passenger

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import dz.kherja.app.R
import dz.kherja.app.data.model.RideOffer
import dz.kherja.app.data.model.RideRequest
import dz.kherja.app.data.model.RideStatus
import dz.kherja.app.ui.navigation.Routes
import dz.kherja.app.ui.shared.DriverCard
import dz.kherja.app.ui.shared.formatDzd
import dz.kherja.app.ui.shared.KherjaButton
import dz.kherja.app.ui.shared.OfflineBanner
import dz.kherja.app.ui.theme.Burgundy
import dz.kherja.app.ui.theme.KherjaCard
import dz.kherja.app.ui.theme.KherjaDestructiveTextButton
import dz.kherja.app.ui.theme.KherjaPrimaryButton
import dz.kherja.app.ui.theme.KherjaSecondaryButton
import dz.kherja.app.ui.theme.KherjaStatusPill
import dz.kherja.app.ui.theme.RoyalBlue
import dz.kherja.app.ui.theme.screenBackground
import dz.kherja.app.ui.viewmodel.NegotiationViewModel

/**
 * inDrive-style price negotiation.
 *
 * BookRide: the passenger proposes a price with a slider + exact field
 * (default = the server estimate; Hay Hydra -> Grande Poste car reference
 * is 850 DA, motorcycle 400 DA). Creating the ride with a proposed fare
 * puts it in status `offered` server-side.
 *
 * FindingDriver: polls GET /rides/{id}/offers and lists driver
 * counter-offers. Accepting one fixes the fare and the ride becomes
 * `accepted` (Agreed screen); the passenger can also send a new price.
 */

/** Proposed-price slider + exact field, used inside BookRide. */
@Composable
fun ProposedPriceSection(
    suggestedFare: Double,
    proposedFare: Double,
    onFareChange: (Double) -> Unit
) {
    var text by remember(proposedFare) { mutableStateOf(proposedFare.toInt().toString()) }
    KherjaCard(modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.negotiation_propose_price), style = MaterialTheme.typography.titleMedium)
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            "${formatDzd(proposedFare)}",
            style = MaterialTheme.typography.headlineSmall.copy(fontSize = 28.sp),
            fontWeight = FontWeight.Bold
        )
        Slider(
            value = proposedFare.toFloat(),
            onValueChange = {
                val stepped = (it / 50f).toInt() * 50f
                onFareChange(stepped.coerceAtLeast(100f).toDouble())
                text = stepped.toInt().toString()
            },
            valueRange = 100f..2000f,
            steps = 37,
            modifier = Modifier.fillMaxWidth(),
            colors = SliderDefaults.colors(
                thumbColor = RoyalBlue,
                activeTrackColor = RoyalBlue,
                inactiveTrackColor = RoyalBlue.copy(alpha = 0.25f)
            )
        )
        OutlinedTextField(
            value = text,
            onValueChange = { value ->
                text = value
                value.toDoubleOrNull()?.let { if (it > 0) onFareChange(it) }
            },
            label = { Text(stringResource(R.string.negotiation_your_price)) },
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            stringResource(R.string.negotiation_suggested_fare, suggestedFare.toInt()),
            style = MaterialTheme.typography.bodySmall, color = Color.Gray
        )
    }
}

/** Driver offers list with accept / decline / counter actions. */
@Composable
fun DriverOffersList(
    offers: List<RideOffer>,
    onAccept: (RideOffer) -> Unit,
    onDecline: (RideOffer) -> Unit,
    onCounter: (Double) -> Unit
) {
    var counterText by remember { mutableStateOf("") }
    Text(stringResource(R.string.negotiation_offers_title), style = MaterialTheme.typography.titleMedium)
    if (offers.isEmpty()) {
        Text(stringResource(R.string.negotiation_no_offers), color = Color.Gray)
        Text(
            stringResource(R.string.negotiation_waiting_drivers),
            style = MaterialTheme.typography.bodySmall, color = Color.Gray
        )
    }
    offers.filter { it.status == "pending" }.forEach { offer ->
        // The API returns no driver display name (offerOut: only driver_id
        // / offered_by_user_id), so a counter-offer is identified by the
        // shortened driver id instead of a bare "—". Plain offers are the
        // rider's own proposals (only the ride owner can POST an offer),
        // so they read as "You offered …".
        val makerId = (offer.driverId ?: offer.offeredByUserId)?.take(8)
        KherjaCard(modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        if (offer.isCounterOffer) {
                            stringResource(R.string.negotiation_counter_offer) +
                                " — ${formatDzd(offer.priceDzd)}" +
                                (makerId?.let { " · ${stringResource(R.string.negotiation_driver_short, it)}" } ?: "")
                        } else {
                            stringResource(R.string.negotiation_you_offered, offer.priceDzd.toInt())
                        },
                        style = MaterialTheme.typography.titleSmall
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        formatDzd(offer.priceDzd),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold
                    )
                }
                if (offer.isCounterOffer) {
                    KherjaStatusPill(
                        text = stringResource(R.string.negotiation_counter_offer),
                        color = Burgundy
                    )
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            Row {
                KherjaPrimaryButton(
                    text = stringResource(R.string.negotiation_accept_offer),
                    onClick = { onAccept(offer) },
                    modifier = Modifier.weight(1f).padding(end = 4.dp)
                )
                KherjaDestructiveTextButton(
                    text = stringResource(R.string.negotiation_decline_offer),
                    onClick = { onDecline(offer) },
                    modifier = Modifier.weight(1f).padding(start = 4.dp)
                )
            }
        }
    }
    Spacer(modifier = Modifier.height(8.dp))
    OutlinedTextField(
        value = counterText,
        onValueChange = { counterText = it },
        label = { Text(stringResource(R.string.negotiation_your_counter)) },
        modifier = Modifier.fillMaxWidth()
    )
    Spacer(modifier = Modifier.height(8.dp))
    KherjaSecondaryButton(
        text = stringResource(R.string.negotiation_new_offer),
        onClick = { counterText.toDoubleOrNull()?.let { if (it > 0) onCounter(it) } },
        enabled = counterText.toDoubleOrNull()?.let { it > 0 } ?: false
    )
}

/** Agreed screen: the final fare after an offer was accepted. */
@Composable
fun AgreedFareScreen(
    ride: RideRequest,
    nav: NavController
) {
    Column(modifier = Modifier.fillMaxSize().screenBackground().padding(16.dp)) {
        OfflineBanner()
        Text(stringResource(R.string.negotiation_agreed_title), style = MaterialTheme.typography.headlineSmall)
        Spacer(modifier = Modifier.height(12.dp))
        KherjaCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier.size(64.dp).background(RoyalBlue, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.Check,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(32.dp)
                    )
                }
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    stringResource(R.string.negotiation_agreed_fare, ride.fareDzd.toInt()),
                    style = MaterialTheme.typography.headlineSmall.copy(fontSize = 28.sp),
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    "${ride.pickup.displayName} → ${ride.dropoff.displayName}",
                    style = MaterialTheme.typography.titleMedium
                )
                Text(
                    stringResource(R.string.ride_accepted),
                    style = MaterialTheme.typography.bodyMedium
                )
            }
        }
        Spacer(modifier = Modifier.height(12.dp))
        ride.driver?.let { DriverCard(it) }
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            stringResource(R.string.negotiation_agreed_note),
            style = MaterialTheme.typography.bodySmall, color = Color.Gray
        )
        Spacer(modifier = Modifier.height(16.dp))
        KherjaPrimaryButton(
            text = stringResource(R.string.ride_view_trip),
            onClick = { nav.navigate(Routes.ACTIVE_TRIP) }
        )
    }
}

/** Finding-driver screen with live negotiation, driven by NegotiationViewModel. */
@Composable
fun FindingDriverNegotiationScreen(
    ride: RideRequest,
    negotiationVm: NegotiationViewModel,
    nav: NavController,
    onCancel: () -> Unit
) {
    val offers by negotiationVm.offers.collectAsState()
    val agreed by negotiationVm.agreedRide.collectAsState()
    val message by negotiationVm.message.collectAsState()

    // Poll GET /rides/{id}/offers every 5s while this screen is shown.
    // The LaunchedEffect is cancelled when the screen leaves, which stops
    // the polling loop (see NegotiationViewModel.pollOffers).
    LaunchedEffect(ride.id) {
        negotiationVm.pollOffers(ride.id)
    }

    if (agreed != null) {
        AgreedFareScreen(ride = agreed!!, nav = nav)
        return
    }
    LazyColumn(modifier = Modifier.fillMaxSize().screenBackground().padding(16.dp)) {
        item {
            OfflineBanner()
            Text(stringResource(R.string.ride_finding_title), style = MaterialTheme.typography.headlineSmall)
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                when (ride.status) {
                    RideStatus.OFFERED -> stringResource(R.string.ride_offered)
                    RideStatus.COUNTER_OFFERED -> stringResource(R.string.ride_counter_offered)
                    RideStatus.ACCEPTED -> stringResource(R.string.ride_accepted)
                    else -> stringResource(R.string.ride_finding_driver)
                },
                style = MaterialTheme.typography.titleMedium
            )
            Text(
                "${formatDzd(ride.fareDzd)} · ${ride.pickup.displayName} → ${ride.dropoff.displayName}",
                style = MaterialTheme.typography.bodyMedium
            )
            if (offers.none { it.status == "pending" }) {
                Spacer(modifier = Modifier.height(12.dp))
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Image(
                        painter = painterResource(R.drawable.bubu),
                        contentDescription = "BUBU",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.size(96.dp).clip(CircleShape)
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        stringResource(R.string.ride_finding_title),
                        style = MaterialTheme.typography.titleMedium
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    SearchingDots()
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
            DriverOffersList(
                offers = offers,
                onAccept = { negotiationVm.acceptOffer(ride.id, it) },
                onDecline = { negotiationVm.declineOffer(ride.id, it) },
                onCounter = { negotiationVm.propose(ride.id, it) }
            )
            message?.let {
                Text(
                    when (it) {
                        "accepted" -> stringResource(R.string.negotiation_offer_accepted)
                        "declined" -> stringResource(R.string.negotiation_offer_declined)
                        else -> stringResource(R.string.error_generic)
                    },
                    color = Color.Gray
                )
            }
            Spacer(modifier = Modifier.height(16.dp))
            KherjaButton(
                text = stringResource(R.string.ride_cancel),
                onClick = onCancel,
                isDestructive = true
            )
        }
        items(offers.filter { it.status != "pending" }) { offer ->
            Text(
                "${offer.kind}: ${formatDzd(offer.priceDzd)} — ${
                    when (offer.status) {
                        "accepted" -> stringResource(R.string.negotiation_offer_accepted)
                        "declined" -> stringResource(R.string.negotiation_offer_declined)
                        else -> offer.status
                    }
                }",
                style = MaterialTheme.typography.bodySmall, color = Color.Gray
            )
        }
    }
}

/**
 * Three animated dots for the searching state. Same pattern as the
 * typing dots in BubuChatScreen, kept local here because this screen
 * has no SettingsViewModel to consult for the reduced-motion setting —
 * the dots are small and decorative.
 */
@Composable
private fun SearchingDots() {
    val transition = rememberInfiniteTransition(label = "negotiation-searching")
    val alphas = (0..2).map { index ->
        transition.animateFloat(
            initialValue = 0.35f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 450, delayMillis = index * 150),
                repeatMode = RepeatMode.Reverse
            ),
            label = "searching-dot-$index"
        )
    }
    Row(
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        for (alpha in alphas) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(Color.Gray.copy(alpha = alpha.value))
            )
        }
    }
}
