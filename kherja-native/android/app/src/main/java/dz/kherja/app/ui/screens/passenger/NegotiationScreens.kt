package dz.kherja.app.ui.screens.passenger

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import dz.kherja.app.R
import dz.kherja.app.data.model.PaymentMethod
import dz.kherja.app.data.model.RideOffer
import dz.kherja.app.data.model.RideRequest
import dz.kherja.app.ui.navigation.Routes
import dz.kherja.app.ui.shared.DriverCard
import dz.kherja.app.ui.shared.formatDzd
import dz.kherja.app.ui.shared.OfflineBanner
import dz.kherja.app.ui.theme.Burgundy
import dz.kherja.app.ui.theme.BubuDominoRow
import dz.kherja.app.ui.theme.BubuTideProgress
import dz.kherja.app.ui.theme.LightGray
import dz.kherja.app.ui.theme.KherjaDestructiveTextButton
import dz.kherja.app.ui.theme.KherjaStatusPill
import dz.kherja.app.ui.theme.RoyalBlue
import dz.kherja.app.ui.viewmodel.NegotiationViewModel
import dz.kherja.app.ui.shared.BubuCard
import dz.kherja.app.ui.shared.BubuDestructiveButton
import dz.kherja.app.ui.shared.BubuPrimaryButton
import dz.kherja.app.ui.shared.BubuSecondaryButton
import dz.kherja.app.ui.theme.SecondaryGray
import dz.kherja.app.ui.theme.SoftBlue
import dz.kherja.app.ui.theme.premiumPageBackground

/**
 * inDrive-style price negotiation.
 *
 * BookRide: the passenger proposes a price with a slider + exact field
 * (default = the server estimate; Hay Hydra -> Grande Poste Economy
 * reference is 320 DA, Comfort 470 DA, motorcycle 250 DA). Creating the ride with a proposed fare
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
    onFareChange: (Double) -> Unit,
    paymentMethod: PaymentMethod = PaymentMethod.CASH
) {
    var text by remember(proposedFare) { mutableStateOf(proposedFare.toInt().toString()) }
    BubuCard(modifier = Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(R.string.negotiation_propose_price),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1f)
            )
            // Stitch P20 payment pill: cash by default (digital is
            // "coming soon" — see the payment card below).
            KherjaStatusPill(
                text = if (paymentMethod == PaymentMethod.CASH) stringResource(R.string.payment_cash)
                else stringResource(R.string.payment_card),
                color = RoyalBlue
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        // Stitch P20 AI Tip: a STATIC info card (not a button) — the
        // tip is fixed copy, it never claims live traffic data.
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .background(SoftBlue, RoundedCornerShape(12.dp))
                .padding(horizontal = 12.dp, vertical = 10.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.AutoAwesome,
                contentDescription = null,
                tint = RoyalBlue,
                modifier = Modifier.size(20.dp)
            )
            Column(modifier = Modifier.padding(start = 10.dp)) {
                Text(
                    stringResource(R.string.negotiation_ai_tip_title),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = RoyalBlue
                )
                Text(
                    stringResource(R.string.negotiation_ai_tip),
                    style = MaterialTheme.typography.bodySmall,
                    color = SecondaryGray
                )
            }
        }
        Spacer(modifier = Modifier.height(12.dp))
        // Stitch P20 stepper: − [fare] DZD + (50 DZD steps, 100–2000).
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            modifier = Modifier.fillMaxWidth()
        ) {
            IconButton(
                onClick = {
                    val next = (proposedFare - 50).coerceAtLeast(100.0)
                    onFareChange(next)
                    text = next.toInt().toString()
                }
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .background(LightGray, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.Remove,
                        contentDescription = null,
                        tint = RoyalBlue,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(horizontal = 16.dp)
            ) {
                Text(
                    "${formatDzd(proposedFare)}",
                    style = MaterialTheme.typography.headlineSmall.copy(fontSize = 28.sp),
                    fontWeight = FontWeight.Bold
                )
                Text(
                    "DZD",
                    style = MaterialTheme.typography.labelSmall,
                    color = SecondaryGray
                )
            }
            IconButton(
                onClick = {
                    val next = (proposedFare + 50).coerceAtMost(2000.0)
                    onFareChange(next)
                    text = next.toInt().toString()
                }
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .background(LightGray, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.Add,
                        contentDescription = null,
                        tint = RoyalBlue,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        }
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
            style = MaterialTheme.typography.bodySmall, color = SecondaryGray
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            stringResource(R.string.negotiation_waiting_drivers),
            style = MaterialTheme.typography.bodySmall, color = SecondaryGray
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
    // The whole list MUST live in one Column: without a layout parent the
    // sibling nodes stack on top of each other at the origin — in the
    // build #15 screenshot the "Counter-offer – 900 DA" card title
    // overlapped the "Your counter-price (DA)" field label and the
    // content clipped at the top edge.
    Column(modifier = Modifier.fillMaxWidth()) {
    Text(stringResource(R.string.negotiation_offers_title), style = MaterialTheme.typography.titleMedium)
    // Explicit gap after the header: in build #15 the offers header
    // overlapped the counter-price field — the single-Column layout
    // plus this spacer keep the header, cards and field on separate
    // lines even when the list re-composes mid-poll.
    Spacer(modifier = Modifier.height(8.dp))
    if (offers.isEmpty()) {
        Text(stringResource(R.string.negotiation_no_offers), color = SecondaryGray)
        Text(
            stringResource(R.string.negotiation_waiting_drivers),
            style = MaterialTheme.typography.bodySmall, color = SecondaryGray
        )
    }
    offers.filter { it.status == "pending" }.forEach { offer ->
        // The API returns no driver display name (offerOut: only driver_id
        // / offered_by_user_id), so a counter-offer is identified by the
        // shortened driver id instead of a bare "—". Plain offers are the
        // rider's own proposals (only the ride owner can POST an offer),
        // so they read as "You offered …".
        val makerId = (offer.driverId ?: offer.offeredByUserId)?.take(8)
        BubuCard(modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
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
                BubuPrimaryButton(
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
    BubuSecondaryButton(
        text = stringResource(R.string.negotiation_new_offer),
        onClick = { counterText.toDoubleOrNull()?.let { if (it > 0) onCounter(it) } },
        enabled = counterText.toDoubleOrNull()?.let { it > 0 } ?: false
    )
    }
}

/** Agreed screen: the final fare after an offer was accepted. */
@Composable
fun AgreedFareScreen(
    ride: RideRequest,
    nav: NavController
) {
    Column(modifier = Modifier.fillMaxSize().premiumPageBackground().padding(16.dp)) {
        OfflineBanner()
        Text(stringResource(R.string.negotiation_agreed_title), style = MaterialTheme.typography.headlineSmall)
        Spacer(modifier = Modifier.height(12.dp))
        BubuCard(modifier = Modifier.fillMaxWidth()) {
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
            style = MaterialTheme.typography.bodySmall, color = SecondaryGray
        )
        Spacer(modifier = Modifier.height(16.dp))
        BubuPrimaryButton(
            text = stringResource(R.string.ride_view_trip),
            onClick = { nav.navigate(Routes.ACTIVE_TRIP) }
        )
    }
}

/** Finding-driver screen with live negotiation, driven by NegotiationViewModel. */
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
    // P-04 layout, prototype order: top bar, radar + "Connecting you…",
    // search-progress card (Step 2 of 3, 62%), route box, fare card,
    // live counter-offers, Cancel request. The "6 drivers" line and the
    // 62% progress are the prototype's fixed reference values (see
    // report) — the offers list below them is live.
    LazyColumn(modifier = Modifier.fillMaxSize().premiumPageBackground().padding(16.dp)) {
        item {
            OfflineBanner()
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .background(Color.White, CircleShape)
                        .clickable { onCancel() },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = null,
                        tint = Color.Black,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Text(
                    stringResource(R.string.ride_finding_title),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f).padding(horizontal = 8.dp)
                )
                Spacer(modifier = Modifier.size(40.dp))
            }
            Spacer(modifier = Modifier.height(16.dp))
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Tide Progress moment (UI Moments): the wave-filled ring
                // shows the same 62% as the search-progress card below.
                BubuTideProgress(progress = 0.62f, size = 150.dp)
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    "Connecting you to nearby drivers…",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )
                Text(
                    "We sent your request to 6 drivers around Hay Hydra",
                    style = MaterialTheme.typography.bodySmall,
                    color = SecondaryGray,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(top = 4.dp)
                )
                Spacer(modifier = Modifier.height(8.dp))
                // Domino Row moment (UI Moments): seven dominoes fall in
                // sequence while the request goes out to drivers.
                BubuDominoRow(fallen = true)
            }
            Spacer(modifier = Modifier.height(16.dp))
            BubuCard(modifier = Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "SEARCH PROGRESS",
                        style = MaterialTheme.typography.labelSmall,
                        color = SecondaryGray,
                        modifier = Modifier.weight(1f)
                    )
                    KherjaStatusPill(text = "Step 2 of 3", color = RoyalBlue)
                }
                Spacer(modifier = Modifier.height(9.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(7.dp)
                        .background(LightGray, RoundedCornerShape(99.dp))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.62f)
                            .height(7.dp)
                            .background(RoyalBlue, RoundedCornerShape(99.dp))
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                Row {
                    Text(
                        "Request sent",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        "Driver accepting…",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Bold,
                        color = RoyalBlue,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        "On the way",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Bold,
                        color = SecondaryGray,
                        textAlign = TextAlign.End,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
            BubuCard(modifier = Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(9.dp)
                            .background(RoyalBlue, CircleShape)
                    )
                    Column(modifier = Modifier.padding(start = 12.dp)) {
                        Text(
                            "Pickup location",
                            style = MaterialTheme.typography.labelSmall,
                            color = SecondaryGray
                        )
                        Text(
                            ride.pickup.displayName,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(9.dp)
                            .background(Burgundy, RoundedCornerShape(2.dp))
                    )
                    Column(modifier = Modifier.padding(start = 12.dp)) {
                        Text(
                            "Destination",
                            style = MaterialTheme.typography.labelSmall,
                            color = SecondaryGray
                        )
                        Text(
                            ride.dropoff.displayName,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
            BubuCard(modifier = Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        (if (ride.vehicleType == dz.kherja.app.data.model.VehicleType.MOTORCYCLE) "MOTO" else "COMFORT") +
                            " · " + if (ride.paymentMethod == dz.kherja.app.data.model.PaymentMethod.CASH) "CASH" else "CARD",
                        style = MaterialTheme.typography.labelSmall,
                        color = SecondaryGray,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        formatDzd(ride.fareDzd),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = RoyalBlue
                    )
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
                    color = SecondaryGray
                )
            }
            Spacer(modifier = Modifier.height(16.dp))
            BubuDestructiveButton(
                text = stringResource(R.string.ride_cancel),
                onClick = onCancel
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
                style = MaterialTheme.typography.bodySmall, color = SecondaryGray
            )
        }
    }
}
