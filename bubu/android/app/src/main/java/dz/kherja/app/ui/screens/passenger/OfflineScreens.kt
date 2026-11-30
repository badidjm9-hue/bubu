package dz.kherja.app.ui.screens.passenger

import android.content.Intent
import android.net.Uri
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
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dz.kherja.app.R
import dz.kherja.app.data.model.OfflineRequestStatus
import dz.kherja.app.data.model.Place
import dz.kherja.app.data.model.VehicleType
import dz.kherja.app.ui.shared.KherjaButton
import dz.kherja.app.ui.shared.formatDzd
import dz.kherja.app.ui.shared.OfflineBanner
import dz.kherja.app.ui.shared.SyncStateBadge
import dz.kherja.app.data.model.SyncState
import dz.kherja.app.ui.viewmodel.OfflineViewModel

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

    LazyColumn(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        item {
            OfflineBanner()
            Text(stringResource(R.string.offline_title), style = MaterialTheme.typography.headlineSmall)
            Spacer(modifier = Modifier.height(8.dp))
            Text(stringResource(R.string.offline_request_note), style = MaterialTheme.typography.bodyMedium)
            Text(
                stringResource(R.string.offline_driver_must_be_online),
                style = MaterialTheme.typography.bodySmall, color = Color.Gray
            )
            Spacer(modifier = Modifier.height(12.dp))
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
            OutlinedTextField(
                value = proposedFare.toInt().toString(),
                onValueChange = { it.toDoubleOrNull()?.let { v -> vm.setProposedFare(v) } },
                label = { Text(stringResource(R.string.negotiation_your_price)) },
                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)
            )
            Text(stringResource(R.string.offline_sms_preview), style = MaterialTheme.typography.titleSmall)
            Text(
                vm.smsText(),
                style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(vertical = 4.dp)
            )
            KherjaButton(
                text = stringResource(R.string.offline_submit),
                onClick = { vm.submit() }
            )
            Spacer(modifier = Modifier.height(8.dp))
            KherjaButton(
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
            error?.let { Text(it, color = Color(0xFF85003F)) }
            if (queuedOffline) {
                Spacer(modifier = Modifier.height(8.dp))
                SyncStateBadge(SyncState.PENDING_SYNC)
                Text(stringResource(R.string.offline_request_saved), color = Color.Gray)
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
            Text(stringResource(R.string.offline_title), style = MaterialTheme.typography.titleMedium)
        }
        items(savedRequests) { saved ->
            Column(modifier = Modifier.padding(vertical = 8.dp)) {
                Text(
                    "${saved.pickup} → ${saved.dropoff} — ${formatDzd(saved.proposedFare ?: 0.0)}",
                    style = MaterialTheme.typography.titleSmall
                )
                Text(
                    if (saved.isConfirmedBooking) stringResource(R.string.offline_confirmed)
                    else if (saved.statusRaw == "PENDING_SYNC") stringResource(R.string.offline_pending)
                    else stringResource(R.string.offline_not_booked),
                    style = MaterialTheme.typography.bodySmall, color = Color.Gray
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
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            if (isConfirmed) stringResource(R.string.offline_confirmed)
            else stringResource(R.string.offline_pending),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold
        )
        Text(smsText, style = MaterialTheme.typography.bodyMedium)
        if (isConfirmed) {
            Text(stringResource(R.string.offline_confirmed_detail))
            confirmationText?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = Color.Gray)
            }
        } else {
            Text(stringResource(R.string.offline_pending_detail), style = MaterialTheme.typography.bodySmall, color = Color.Gray)
            Text(stringResource(R.string.offline_not_booked), fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(8.dp))
            KherjaButton(
                text = stringResource(R.string.offline_check_status),
                onClick = onCheckStatus
            )
        }
    }
}
