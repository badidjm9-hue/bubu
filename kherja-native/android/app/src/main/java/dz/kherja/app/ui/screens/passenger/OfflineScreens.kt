package dz.kherja.app.ui.screens.passenger

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dz.kherja.app.R
import dz.kherja.app.data.model.OfflineRequestStatus
import dz.kherja.app.data.model.Place
import dz.kherja.app.data.model.VehicleType
import dz.kherja.app.ui.shared.KherjaMap
import dz.kherja.app.ui.shared.OfflineBanner
import dz.kherja.app.ui.shared.SyncStateBadge
import dz.kherja.app.ui.shared.formatDzd
import dz.kherja.app.data.model.SyncState
import dz.kherja.app.ui.theme.RoyalBlue
import dz.kherja.app.ui.theme.KherjaChip
import dz.kherja.app.ui.theme.KherjaStatusPill
import dz.kherja.app.ui.theme.softCardShadow
import dz.kherja.app.ui.viewmodel.OfflineViewModel
import dz.kherja.app.ui.shared.BubuCard
import dz.kherja.app.ui.shared.BubuPrimaryButton
import dz.kherja.app.ui.shared.BubuSecondaryButton
import dz.kherja.app.ui.theme.Burgundy
import dz.kherja.app.ui.theme.PremiumAmber
import dz.kherja.app.ui.theme.PremiumSuccessGreen
import dz.kherja.app.ui.theme.SecondaryGray
import dz.kherja.app.ui.theme.premiumPageBackground

/**
 * BUBU Offline request UI (POST /offline-requests).
 *
 * The passenger can request a ride without internet: the request goes by
 * SMS, the driver must be online, and confirmation returns by SMS. The
 * screen shows honest states and NEVER shows the ride as booked before
 * the server confirms it (status `matched` + ride_id).
 *
 * When the phone itself is offline, the request is queued on the phone
 * (Pending Synchronization) and the SMS text is shown so the passenger
 * can also send it from their own SMS app. The SMS gateway is a
 * server-side placeholder — see backend/server/README.md.
 */
/**
 * BUBU Offline request UI (POST /offline-requests) — P-12 layout,
 * prototype order: amber "You are offline" warning (nothing below is
 * shown as booked or paid), cached map, Available-offline list, BUBU
 * SMS explainer, request form, prepared-request summary, SMS preview,
 * Submit / Send-by-SMS, auto-sync note, confirmation card, saved
 * requests.
 *
 * The passenger can request a ride without internet: the request goes by
 * SMS, the driver must be online, and confirmation returns by SMS. The
 * screen shows honest states and NEVER shows the ride as booked before
 * the server confirms it (status `matched` + ride_id).
 *
 * When the phone itself is offline, the request is queued on the phone
 * (Pending Synchronization) and the SMS text is shown so the passenger
 * can also send it from their own SMS app. The SMS gateway is a
 * server-side placeholder — see backend/server/README.md.
 */
@Composable
fun OfflineRequestScreen(vm: OfflineViewModel, userPhone: String) {
    val context = LocalContext.current
    val pickup by vm.pickup.collectAsState()
    val dropoff by vm.dropoff.collectAsState()
    val vehicleType by vm.vehicleType.collectAsState()
    val proposedFare by vm.proposedFare.collectAsState()
    val phone by vm.phone.collectAsState()
    val request by vm.request.collectAsState()
    val queuedOffline by vm.queuedOffline.collectAsState()
    val error by vm.error.collectAsState()
    val savedRequests by vm.savedRequests.collectAsState(initial = emptyList())
    var pickupText by remember { mutableStateOf(pickup.displayName) }
    var dropoffText by remember { mutableStateOf(dropoff.displayName) }
    var phoneText by remember { mutableStateOf(if (phone.isBlank()) userPhone else phone) }

    LazyColumn(modifier = Modifier.fillMaxSize().premiumPageBackground().padding(16.dp)) {
        item {
            OfflineBanner()
            Text(stringResource(R.string.offline_title), style = MaterialTheme.typography.headlineSmall)
            Spacer(modifier = Modifier.height(12.dp))
            // Amber warning (prototype P-12): nothing below is booked/paid.
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(PremiumAmber.copy(alpha = 0.15f), RoundedCornerShape(12.dp))
                    .border(1.dp, PremiumAmber.copy(alpha = 0.3f), RoundedCornerShape(12.dp))
                    .padding(16.dp)
            ) {
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "⚠ You are offline",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f)
                        )
                        KherjaStatusPill(text = "Cached map", color = RoyalBlue)
                    }
                    Text(
                        "Live matching, tracking and digital payment need internet. Nothing below is shown as booked or paid.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = PremiumAmber,
                        modifier = Modifier.padding(top = 5.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
            // Cached map (placeholder map while offline / without a key).
            KherjaMap(pickup = pickup, dropoff = dropoff)
            Spacer(modifier = Modifier.height(12.dp))
            // Available offline (prototype P-12).
            BubuCard(modifier = Modifier.fillMaxWidth()) {
                listOf(
                    "Cached profile",
                    "Saved addresses",
                    "Recent trips",
                    "Emergency & support info"
                ).forEach { label ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp)
                    ) {
                        Text(
                            label,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f)
                        )
                        KherjaStatusPill(text = "Available offline", color = PremiumSuccessGreen)
                    }
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
            BubuCard(modifier = Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Image(
                        painter = painterResource(R.drawable.bubu),
                        contentDescription = "BUBU",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.size(48.dp).clip(CircleShape)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text(stringResource(R.string.offline_request_note), style = MaterialTheme.typography.bodyMedium)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            stringResource(R.string.offline_driver_must_be_online),
                            style = MaterialTheme.typography.bodySmall, color = SecondaryGray
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
            BubuCard(modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = phoneText,
                    onValueChange = { phoneText = it; vm.setPhone(it) },
                    label = { Text(stringResource(R.string.auth_phone_prompt)) },
                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)
                )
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
                    value = dropoffText,
                    onValueChange = {
                        dropoffText = it
                        vm.setDropoff(Place(addressText = it, latitude = dropoff.latitude, longitude = dropoff.longitude))
                    },
                    label = { Text(stringResource(R.string.ride_destination)) },
                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)
                )
                Text(stringResource(R.string.ride_vehicle), style = MaterialTheme.typography.titleMedium)
                Spacer(modifier = Modifier.height(8.dp))
                Row {
                    KherjaChip(
                        selected = vehicleType == VehicleType.CAR,
                        onClick = { vm.setVehicleType(VehicleType.CAR) },
                        label = stringResource(R.string.vehicle_car),
                        modifier = Modifier.padding(end = 8.dp)
                    )
                    KherjaChip(
                        selected = vehicleType == VehicleType.MOTORCYCLE,
                        onClick = { vm.setVehicleType(VehicleType.MOTORCYCLE) },
                        label = stringResource(R.string.vehicle_motorcycle)
                    )
                }
                OutlinedTextField(
                    value = proposedFare.toInt().toString(),
                    onValueChange = { it.toDoubleOrNull()?.let { v -> vm.setProposedFare(v) } },
                    label = { Text(stringResource(R.string.negotiation_your_price)) },
                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)
                )
            }
            Spacer(modifier = Modifier.height(12.dp))
            // Prepared request (prototype P-12): live form summary. The
            // chip reads "Pending sync" only once the request is actually
            // queued offline; before that it is "Not sent yet". The
            // prototype's "KH-OFF-8412" idempotency key has no model
            // field — the real request id is shown once one exists.
            BubuCard(modifier = Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "Prepared request",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f)
                    )
                    KherjaStatusPill(
                        text = if (queuedOffline) "Pending sync" else "Not sent yet",
                        color = if (queuedOffline) PremiumAmber else SecondaryGray
                    )
                }
                val vehicleLabel =
                    if (vehicleType == VehicleType.CAR) "Comfort" else "Moto"
                Text(
                    "${pickup.displayName} → ${dropoff.displayName} · $vehicleLabel · est. ${formatDzd(proposedFare)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = SecondaryGray,
                    modifier = Modifier.padding(top = 5.dp)
                )
                request?.let {
                    Text(
                        "Request ${it.id.take(8)} — will send once, no duplicates, when connection returns.",
                        style = MaterialTheme.typography.bodySmall,
                        color = SecondaryGray,
                        modifier = Modifier.padding(top = 5.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
            Text(stringResource(R.string.offline_sms_preview), style = MaterialTheme.typography.titleSmall)
            Spacer(modifier = Modifier.height(8.dp))
            BubuCard(modifier = Modifier.fillMaxWidth()) {
                Text(
                    vm.smsText(),
                    style = MaterialTheme.typography.bodyLarge.copy(fontFamily = FontFamily.Monospace),
                    fontWeight = FontWeight.Bold
                )
            }
            Spacer(modifier = Modifier.height(12.dp))
            BubuPrimaryButton(
                text = stringResource(R.string.offline_submit),
                onClick = { vm.submit() }
            )
            Spacer(modifier = Modifier.height(8.dp))
            BubuSecondaryButton(
                text = stringResource(R.string.offline_send_sms),
                onClick = {
                    // Opens the user's own SMS app with the request text.
                    // The recipient is the BUBU Offline gateway number —
                    // still unknown (OfflineRequest.GATEWAY_NUMBER is null
                    // until the backend team supplies it; see
                    // android/README.md). Until then the composer opens with
                    // no prefilled recipient so the user can enter the
                    // number; the number is never invented.
                    val gateway = dz.kherja.app.data.model.OfflineRequest.GATEWAY_NUMBER
                    val uri = if (gateway.isNullOrBlank()) "smsto:" else "smsto:$gateway"
                    val intent = Intent(Intent.ACTION_SENDTO, Uri.parse(uri)).apply {
                        putExtra("sms_body", vm.smsText())
                    }
                    context.startActivity(intent)
                }
            )
            Text(
                "Auto-sync + retry with backoff on reconnect",
                style = MaterialTheme.typography.bodySmall,
                color = SecondaryGray,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
            )
            // Error sentinels are mapped to user-facing text, never shown raw.
            error?.let {
                Text(
                    when (it) {
                        "phone_required" -> stringResource(R.string.offline_phone_required)
                        else -> it
                    },
                    color = Burgundy
                )
            }
            if (queuedOffline) {
                Spacer(modifier = Modifier.height(8.dp))
                SyncStateBadge(SyncState.PENDING_SYNC)
                Text(stringResource(R.string.offline_request_saved), color = SecondaryGray)
            }
            request?.let { req ->
                Spacer(modifier = Modifier.height(16.dp))
                SmsConfirmationCard(
                    status = req.status,
                    smsText = req.smsText,
                    confirmationText = req.confirmationSmsText,
                    isConfirmed = req.isConfirmedBooking,
                    onCheckStatus = { vm.checkStatus(req.id) }
                )
            }
        }
        item {
            Spacer(modifier = Modifier.height(16.dp))
            Text("Saved requests", style = MaterialTheme.typography.titleMedium)
        }
        items(savedRequests) { saved ->
            val (statusTextRes, statusColor) = when {
                saved.isConfirmedBooking -> R.string.offline_confirmed to PremiumSuccessGreen
                saved.statusRaw == "PENDING_SYNC" -> R.string.offline_pending to PremiumAmber
                else -> R.string.offline_not_booked to SecondaryGray
            }
            BubuCard(
                modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                // Opens the saved request as the current one: its status
                // card appears at the top with Check Status, and the server
                // copy is refreshed when online (see selectSavedRequest).
                onClick = { vm.selectSavedRequest(saved) }
            ) {
                Text(
                    "${saved.pickup} → ${saved.dropoff} — ${formatDzd(saved.proposedFare ?: 0.0)}",
                    style = MaterialTheme.typography.titleSmall
                )
                Spacer(modifier = Modifier.height(8.dp))
                KherjaStatusPill(
                    text = stringResource(statusTextRes),
                    color = statusColor
                )
            }
        }
    }
}

/** SMS confirmation card: pending vs confirmed, never "booked" early. */
@Composable
fun SmsConfirmationCard(
    status: OfflineRequestStatus,
    smsText: String,
    confirmationText: String?,
    isConfirmed: Boolean,
    onCheckStatus: () -> Unit
) {
    val tint = if (isConfirmed) PremiumSuccessGreen.copy(alpha = 0.12f) else PremiumAmber.copy(alpha = 0.15f)
    val accent = if (isConfirmed) PremiumSuccessGreen else PremiumAmber
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .softCardShadow()
            .background(tint, RoundedCornerShape(12.dp))
            .border(1.dp, accent.copy(alpha = 0.3f), RoundedCornerShape(12.dp))
            .padding(16.dp)
    ) {
        Column {
            Text(
                if (isConfirmed) stringResource(R.string.offline_confirmed)
                else stringResource(R.string.offline_pending),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = accent
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(smsText, style = MaterialTheme.typography.bodyMedium)
            if (isConfirmed) {
                Text(stringResource(R.string.offline_confirmed_detail))
                confirmationText?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = SecondaryGray)
                }
            } else {
                Text(stringResource(R.string.offline_pending_detail), style = MaterialTheme.typography.bodySmall, color = SecondaryGray)
                Text(stringResource(R.string.offline_not_booked), fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(8.dp))
                BubuSecondaryButton(
                    text = stringResource(R.string.offline_check_status),
                    onClick = onCheckStatus
                )
            }
        }
    }
}
