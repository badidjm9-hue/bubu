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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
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
    Text(stringResource(R.string.negotiation_propose_price), style = MaterialTheme.typography.titleMedium)
    Text(
        stringResource(R.string.negotiation_suggested_fare, suggestedFare.toInt()),
        style = MaterialTheme.typography.bodySmall, color = Color.Gray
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
        modifier = Modifier.fillMaxWidth()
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
    Text(
        "${formatDzd(proposedFare)}",
        style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold
    )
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
        Column(modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
            Text(
                if (offer.isCounterOffer) {
                    stringResource(R.string.negotiation_counter_offer) + " — ${formatDzd(offer.priceDzd)}"
                } else {
                    stringResource(R.string.negotiation_driver_offer, "—", offer.priceDzd.toInt())
                },
                style = MaterialTheme.typography.titleSmall
            )
            Row {
                KherjaButton(
                    text = stringResource(R.string.negotiation_accept_offer),
                    onClick = { onAccept(offer) },
                    modifier = Modifier.weight(1f).padding(end = 4.dp)
                )
                KherjaButton(
                    text = stringResource(R.string.negotiation_decline_offer),
                    onClick = { onDecline(offer) },
                    isDestructive = true,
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
    KherjaButton(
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
    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        OfflineBanner()
        Text(stringResource(R.string.negotiation_agreed_title), style = MaterialTheme.typography.headlineSmall)
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            stringResource(R.string.negotiation_agreed_fare, ride.fareDzd.toInt()),
            style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold
        )
        Text(
            "${ride.pickup.displayName} → ${ride.dropoff.displayName}",
            style = MaterialTheme.typography.titleMedium
        )
        Text(
            stringResource(R.string.ride_accepted),
            style = MaterialTheme.typography.bodyMedium
        )
        Spacer(modifier = Modifier.height(12.dp))
        ride.driver?.let { DriverCard(it) }
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            stringResource(R.string.negotiation_agreed_note),
            style = MaterialTheme.typography.bodySmall, color = Color.Gray
        )
        Spacer(modifier = Modifier.height(16.dp))
        KherjaButton(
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
    LazyColumn(modifier = Modifier.fillMaxSize().padding(16.dp)) {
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
