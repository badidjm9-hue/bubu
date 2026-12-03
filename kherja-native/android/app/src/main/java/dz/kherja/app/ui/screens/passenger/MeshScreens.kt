package dz.kherja.app.ui.screens.passenger

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import dz.kherja.app.KherjaApp
import dz.kherja.app.R
import dz.kherja.app.data.model.DriverApprovalStatus
import dz.kherja.app.data.model.OfflineRequestStatus
import dz.kherja.app.ui.navigation.Routes
import dz.kherja.app.ui.shared.BubuCard
import dz.kherja.app.ui.shared.BubuFeedbackBanner
import dz.kherja.app.ui.shared.BubuFeedbackKind
import dz.kherja.app.ui.shared.BubuPrimaryButton
import dz.kherja.app.ui.shared.BubuSecondaryButton
import dz.kherja.app.ui.shared.GlassCard
import dz.kherja.app.ui.shared.OfflineBanner
import dz.kherja.app.ui.shared.SyncStateBadge
import dz.kherja.app.ui.shared.formatDzd
import dz.kherja.app.data.model.SyncState
import dz.kherja.app.ui.theme.Burgundy
import dz.kherja.app.ui.theme.DarkNavy
import dz.kherja.app.ui.theme.KherjaStatusPill
import dz.kherja.app.ui.theme.PremiumAmber
import dz.kherja.app.ui.theme.PremiumSuccessGreen
import dz.kherja.app.ui.theme.RoyalBlue
import dz.kherja.app.ui.theme.SecondaryGray
import dz.kherja.app.ui.theme.ScreenPadding
import dz.kherja.app.ui.theme.CardGap
import dz.kherja.app.ui.theme.premiumPageBackground
import dz.kherja.app.ui.viewmodel.DriverViewModel
import dz.kherja.app.ui.viewmodel.OfflineViewModel
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

/**
 * Stitch Offline Mesh screens (M01–M08, Dec 2026 masterplan).
 *
 * There is NO BLE multi-hop backend in this build: no Bluetooth LE
 * scanning, no relay, no multi-hop delivery, no mesh SOS dispatch.
 * These screens therefore show honest states only, built on what
 * really exists:
 * - the real offline SMS ride flow (OfflineViewModel /
 *   POST /offline-requests, confirmation only on MATCHED + ride_id),
 * - the real sync queue (OfflineSyncService.pending / SYNC_LIST),
 * - the four real sync states (Available Offline / Pending
 *   Synchronization / Confirmed Online / Synchronization Failed),
 * - real phone actions for SOS (ACTION_DIAL to 14 / 17 / 1548, SMS
 *   composer to the user's own stored emergency contacts).
 *
 * NOTHING here shows a ride as booked, a driver as matched, a payment
 * as succeeded, or a parcel as delivered while offline. BLE node
 * counts, hop counts, relay claims and dispatch confirmations from
 * the Stitch HTML are sample data with no backend and are not shown.
 */

// ---------------------------------------------------------------------------
// Emergency contacts — stored on this phone only (SharedPreferences).
// No contacts are ever invented; the list starts empty.
// ---------------------------------------------------------------------------

data class EmergencyContact(
    val name: String,
    val phone: String,
    val sosEnabled: Boolean = true
)

private const val EMERGENCY_PREFS = "bubu_emergency_contacts"
private const val EMERGENCY_KEY = "contacts_json"

fun loadEmergencyContacts(context: Context): List<EmergencyContact> {
    val raw = context.getSharedPreferences(EMERGENCY_PREFS, Context.MODE_PRIVATE)
        .getString(EMERGENCY_KEY, null) ?: return emptyList()
    return try {
        val arr = JSONArray(raw)
        (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            EmergencyContact(
                name = o.optString("name"),
                phone = o.optString("phone"),
                sosEnabled = o.optBoolean("sosEnabled", true)
            )
        }.filter { it.name.isNotBlank() && it.phone.isNotBlank() }
    } catch (e: Exception) {
        emptyList()
    }
}

fun saveEmergencyContacts(context: Context, contacts: List<EmergencyContact>) {
    val arr = JSONArray()
    contacts.forEach { c ->
        arr.put(JSONObject().apply {
            put("name", c.name)
            put("phone", c.phone)
            put("sosEnabled", c.sosEnabled)
        })
    }
    context.getSharedPreferences(EMERGENCY_PREFS, Context.MODE_PRIVATE)
        .edit().putString(EMERGENCY_KEY, arr.toString()).apply()
}

// ---------------------------------------------------------------------------
// M01 — Passenger Offline Mesh Hub
// ---------------------------------------------------------------------------

@Composable
fun MeshPassengerHubScreen(offlineVm: OfflineViewModel, navController: NavController) {
    val context = LocalContext.current
    val queuedOffline by offlineVm.queuedOffline.collectAsState()
    val request by offlineVm.request.collectAsState()
    val container = (context.applicationContext as? KherjaApp)?.container
    val pending by (container?.syncService?.pending?.collectAsState()
        ?: remember { mutableStateOf(emptyList()) })
    Column(
        modifier = Modifier.fillMaxSize().premiumPageBackground().padding(ScreenPadding)
            .verticalScroll(rememberScrollState())
    ) {
        OfflineBanner()
        Text(stringResource(R.string.stitch_mesh_title), style = MaterialTheme.typography.headlineSmall)
        Text(
            stringResource(R.string.stitch_mesh_sub),
            style = MaterialTheme.typography.bodySmall, color = SecondaryGray,
            modifier = Modifier.padding(top = 4.dp)
        )
        Spacer(modifier = Modifier.height(CardGap))
        GlassCard {
            Text(
                stringResource(R.string.stitch_mesh_ble_off),
                style = MaterialTheme.typography.titleMedium,
                color = DarkNavy
            )
            Text(
                stringResource(R.string.stitch_mesh_ble_off_body),
                style = MaterialTheme.typography.bodyMedium,
                color = SecondaryGray,
                modifier = Modifier.padding(top = 6.dp)
            )
            Text(
                stringResource(R.string.stitch_mesh_relay_note),
                style = MaterialTheme.typography.bodySmall,
                color = SecondaryGray,
                modifier = Modifier.padding(top = 6.dp)
            )
        }
        Spacer(modifier = Modifier.height(CardGap))
        BubuCard {
            Text(stringResource(R.string.stitch_mesh_request), style = MaterialTheme.typography.titleMedium)
            Text(
                stringResource(R.string.stitch_mesh_request_body),
                style = MaterialTheme.typography.bodySmall,
                color = SecondaryGray,
                modifier = Modifier.padding(top = 4.dp, bottom = 8.dp)
            )
            // Real action: the SMS composer with the prepared request
            // text (same text as BUBU Offline). No mesh broadcast exists.
            BubuPrimaryButton(
                text = stringResource(R.string.offline_send_sms),
                onClick = {
                    val gateway = dz.kherja.app.data.model.OfflineRequest.GATEWAY_NUMBER
                    val uri = if (gateway.isNullOrBlank()) "smsto:" else "smsto:$gateway"
                    val intent = Intent(Intent.ACTION_SENDTO, Uri.parse(uri)).apply {
                        putExtra("sms_body", offlineVm.smsText())
                    }
                    context.startActivity(intent)
                }
            )
            Spacer(modifier = Modifier.height(8.dp))
            BubuSecondaryButton(
                text = stringResource(R.string.stitch_mesh_progress_title),
                onClick = { navController.navigate(Routes.MESH_PROGRESS) }
            )
        }
        Spacer(modifier = Modifier.height(CardGap))
        BubuCard(
            onClick = { navController.navigate(Routes.SYNC_LIST) }
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.stitch_mesh_sync_queue), style = MaterialTheme.typography.titleSmall)
                    Text(
                        if (pending.isNotEmpty()) stringResource(R.string.stitch_mesh_pending, pending.size)
                        else stringResource(R.string.stitch_mesh_none_pending),
                        style = MaterialTheme.typography.bodySmall,
                        color = SecondaryGray,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }
                SyncStateBadge(
                    if (pending.isNotEmpty()) SyncState.PENDING_SYNC else SyncState.AVAILABLE_OFFLINE
                )
            }
        }
        if (queuedOffline || request != null) {
            Spacer(modifier = Modifier.height(8.dp))
            BubuFeedbackBanner(
                kind = BubuFeedbackKind.Info,
                message = stringResource(R.string.offline_not_booked)
            )
        }
        Spacer(modifier = Modifier.height(CardGap))
        Row {
            BubuSecondaryButton(
                text = stringResource(R.string.stitch_mesh_ble_title),
                onClick = { navController.navigate(Routes.MESH_BLE) },
                modifier = Modifier.weight(1f).padding(end = 4.dp)
            )
            BubuSecondaryButton(
                text = stringResource(R.string.safety_sos),
                onClick = { navController.navigate(Routes.MESH_SOS) },
                modifier = Modifier.weight(1f).padding(start = 4.dp)
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        BubuSecondaryButton(
            text = stringResource(R.string.stitch_mesh_trip_title),
            onClick = { navController.navigate(Routes.MESH_TRIP) }
        )
    }
}

// ---------------------------------------------------------------------------
// M02 — Driver Offline Mesh Hub
// ---------------------------------------------------------------------------

@Composable
fun MeshDriverHubScreen(driverVm: DriverViewModel, navController: NavController) {
    val approval by driverVm.approvalStatus.collectAsState()
    val context = LocalContext.current
    val container = (context.applicationContext as? KherjaApp)?.container
    val pending by (container?.syncService?.pending?.collectAsState()
        ?: remember { mutableStateOf(emptyList()) })
    Column(
        modifier = Modifier.fillMaxSize().premiumPageBackground().padding(ScreenPadding)
            .verticalScroll(rememberScrollState())
    ) {
        OfflineBanner()
        Text(stringResource(R.string.stitch_mesh_driver_title), style = MaterialTheme.typography.headlineSmall)
        Spacer(modifier = Modifier.height(CardGap))
        if (approval != DriverApprovalStatus.APPROVED) {
            BubuCard {
                Text(
                    stringResource(R.string.driver_online_blocked),
                    style = MaterialTheme.typography.bodyMedium,
                    color = Burgundy
                )
            }
            Spacer(modifier = Modifier.height(CardGap))
        }
        GlassCard {
            Text(
                stringResource(R.string.stitch_mesh_ble_off),
                style = MaterialTheme.typography.titleMedium,
                color = DarkNavy
            )
            Text(
                stringResource(R.string.stitch_mesh_ble_off_body),
                style = MaterialTheme.typography.bodyMedium,
                color = SecondaryGray,
                modifier = Modifier.padding(top = 6.dp)
            )
        }
        Spacer(modifier = Modifier.height(CardGap))
        BubuCard {
            Text(stringResource(R.string.stitch_mesh_accept_offline), style = MaterialTheme.typography.titleMedium)
            Text(
                stringResource(R.string.stitch_mesh_accept_body),
                style = MaterialTheme.typography.bodySmall,
                color = SecondaryGray,
                modifier = Modifier.padding(top = 4.dp)
            )
            Text(
                stringResource(R.string.stitch_mesh_no_relayed),
                style = MaterialTheme.typography.bodySmall,
                color = SecondaryGray,
                modifier = Modifier.padding(top = 8.dp)
            )
        }
        Spacer(modifier = Modifier.height(CardGap))
        BubuCard {
            Text(stringResource(R.string.stitch_mesh_relay_packets), style = MaterialTheme.typography.titleMedium)
            Text(
                stringResource(R.string.stitch_mesh_relay_body),
                style = MaterialTheme.typography.bodySmall,
                color = SecondaryGray,
                modifier = Modifier.padding(top = 4.dp)
            )
            Text(
                stringResource(R.string.stitch_mesh_relay_note),
                style = MaterialTheme.typography.bodySmall,
                color = SecondaryGray,
                modifier = Modifier.padding(top = 4.dp)
            )
        }
        Spacer(modifier = Modifier.height(CardGap))
        BubuCard(
            onClick = { navController.navigate(Routes.SYNC_LIST) }
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.stitch_mesh_event_log), style = MaterialTheme.typography.titleSmall)
                    Text(
                        if (pending.isNotEmpty()) stringResource(R.string.stitch_mesh_pending, pending.size)
                        else stringResource(R.string.stitch_mesh_none_pending),
                        style = MaterialTheme.typography.bodySmall,
                        color = SecondaryGray,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                    Text(
                        stringResource(R.string.stitch_mesh_event_body),
                        style = MaterialTheme.typography.bodySmall,
                        color = SecondaryGray
                    )
                }
                SyncStateBadge(
                    if (pending.isNotEmpty()) SyncState.PENDING_SYNC else SyncState.AVAILABLE_OFFLINE
                )
            }
        }
        Spacer(modifier = Modifier.height(CardGap))
        Row {
            BubuSecondaryButton(
                text = stringResource(R.string.stitch_mesh_review_offer),
                onClick = { navController.navigate(Routes.MESH_OFFER) },
                modifier = Modifier.weight(1f).padding(end = 4.dp)
            )
            BubuSecondaryButton(
                text = stringResource(R.string.safety_sos),
                onClick = { navController.navigate(Routes.MESH_SOS) },
                modifier = Modifier.weight(1f).padding(start = 4.dp)
            )
        }
    }
}

// ---------------------------------------------------------------------------
// M03 — BLE Discovery & Relay Devices
// ---------------------------------------------------------------------------

/** M03: no BLE backend — no scan is run and no nodes are shown. */
@Composable
fun MeshBleScreen(navController: NavController) {
    var checked by remember { mutableStateOf(false) }
    Column(
        modifier = Modifier.fillMaxSize().premiumPageBackground().padding(ScreenPadding)
            .verticalScroll(rememberScrollState())
    ) {
        OfflineBanner()
        Text(stringResource(R.string.stitch_mesh_ble_title), style = MaterialTheme.typography.headlineSmall)
        Text(
            stringResource(R.string.stitch_mesh_ephemeral),
            style = MaterialTheme.typography.bodySmall,
            color = SecondaryGray,
            modifier = Modifier.padding(top = 4.dp)
        )
        Spacer(modifier = Modifier.height(CardGap))
        BubuCard {
            Text(
                stringResource(R.string.stitch_mesh_no_nodes),
                style = MaterialTheme.typography.bodyMedium
            )
            Text(
                stringResource(R.string.stitch_mesh_ble_off_body),
                style = MaterialTheme.typography.bodySmall,
                color = SecondaryGray,
                modifier = Modifier.padding(top = 8.dp)
            )
        }
        if (checked) {
            Spacer(modifier = Modifier.height(8.dp))
            BubuFeedbackBanner(
                kind = BubuFeedbackKind.Info,
                message = stringResource(R.string.stitch_mesh_no_nodes)
            )
        }
        Spacer(modifier = Modifier.height(CardGap))
        BubuSecondaryButton(
            text = stringResource(R.string.common_retry),
            onClick = { checked = true }
        )
        Spacer(modifier = Modifier.height(CardGap))
        Text(
            stringResource(R.string.stitch_mesh_os_note),
            style = MaterialTheme.typography.bodySmall,
            color = SecondaryGray
        )
        Spacer(modifier = Modifier.height(CardGap))
        BubuSecondaryButton(
            text = stringResource(R.string.common_back),
            onClick = { navController.popBackStack() }
        )
    }
}

// ---------------------------------------------------------------------------
// M04 — Multi-Hop Request Progress
// ---------------------------------------------------------------------------

/**
 * M04: progress of the real offline SMS request — never fake hops.
 * Steps come from the request state: saved on this phone, sent by
 * SMS, driver accepted, confirmed (MATCHED + ride_id). Confirm is
 * enabled only once the server confirms the booking.
 */
@Composable
fun MeshProgressScreen(offlineVm: OfflineViewModel, navController: NavController) {
    val request by offlineVm.request.collectAsState()
    val queuedOffline by offlineVm.queuedOffline.collectAsState()
    Column(
        modifier = Modifier.fillMaxSize().premiumPageBackground().padding(ScreenPadding)
            .verticalScroll(rememberScrollState())
    ) {
        OfflineBanner()
        Text(stringResource(R.string.stitch_mesh_progress_title), style = MaterialTheme.typography.headlineSmall)
        if (request == null && !queuedOffline) {
            Text(
                stringResource(R.string.stitch_mesh_no_request),
                color = SecondaryGray,
                modifier = Modifier.padding(top = 8.dp)
            )
            Spacer(modifier = Modifier.height(CardGap))
            BubuPrimaryButton(
                text = stringResource(R.string.offline_send_sms),
                onClick = { navController.navigate(Routes.MESH_PASSENGER) }
            )
            return
        }
        Spacer(modifier = Modifier.height(CardGap))
        val status = request?.status
        val steps = listOf(
            stringResource(R.string.stitch_mesh_step_saved) to true,
            stringResource(R.string.stitch_mesh_step_sms) to (request != null),
            stringResource(R.string.stitch_mesh_step_accepted) to
                (status == OfflineRequestStatus.ACCEPTED || status == OfflineRequestStatus.DISPATCHED || status == OfflineRequestStatus.MATCHED),
            stringResource(R.string.stitch_mesh_step_confirmed) to (request?.isConfirmedBooking == true)
        )
        BubuCard {
            steps.forEachIndexed { index, (label, done) ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)
                ) {
                    KherjaStatusPill(
                        text = if (done) "✓" else "${index + 1}",
                        color = if (done) PremiumSuccessGreen else SecondaryGray
                    )
                    Text(
                        label,
                        style = MaterialTheme.typography.titleSmall,
                        modifier = Modifier.padding(start = 12.dp)
                    )
                }
            }
            if (request?.isConfirmedBooking != true) {
                Text(
                    stringResource(R.string.stitch_mesh_step_waiting),
                    style = MaterialTheme.typography.bodySmall,
                    color = PremiumAmber,
                    modifier = Modifier.padding(top = 8.dp)
                )
            }
        }
        Spacer(modifier = Modifier.height(CardGap))
        Text(
            stringResource(R.string.stitch_mesh_not_booked),
            style = MaterialTheme.typography.bodySmall,
            color = SecondaryGray
        )
        request?.let { req ->
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                "${req.pickup} → ${req.dropoff} · ${formatDzd(req.proposedFare ?: 0.0)}",
                style = MaterialTheme.typography.bodyMedium
            )
        }
        Spacer(modifier = Modifier.height(CardGap))
        BubuSecondaryButton(
            text = stringResource(R.string.offline_check_status),
            onClick = { request?.let { offlineVm.checkStatus(it.id) } },
            enabled = request != null
        )
        Spacer(modifier = Modifier.height(8.dp))
        BubuPrimaryButton(
            text = stringResource(R.string.stitch_mesh_confirm),
            onClick = { navController.navigate(Routes.PASSENGER_HOME) },
            enabled = request?.isConfirmedBooking == true
        )
    }
}

// ---------------------------------------------------------------------------
// M05 — Offline Ride Offer & Driver Response
// ---------------------------------------------------------------------------

/** M05: no offline offers are delivered to drivers in this build — honest empty state. */
@Composable
fun MeshOfferScreen(navController: NavController) {
    Column(
        modifier = Modifier.fillMaxSize().premiumPageBackground().padding(ScreenPadding)
            .verticalScroll(rememberScrollState())
    ) {
        OfflineBanner()
        Text(stringResource(R.string.stitch_mesh_offer_title), style = MaterialTheme.typography.headlineSmall)
        Spacer(modifier = Modifier.height(CardGap))
        BubuCard {
            Text(
                stringResource(R.string.stitch_mesh_offer_empty),
                style = MaterialTheme.typography.titleMedium
            )
            Text(
                stringResource(R.string.stitch_mesh_offer_empty_body),
                style = MaterialTheme.typography.bodyMedium,
                color = SecondaryGray,
                modifier = Modifier.padding(top = 6.dp)
            )
        }
        Spacer(modifier = Modifier.height(CardGap))
        BubuPrimaryButton(
            text = stringResource(R.string.stitch_mesh_offer_view_requests),
            onClick = { navController.navigate(Routes.DRIVER_DASHBOARD) }
        )
    }
}

// ---------------------------------------------------------------------------
// M06 — Offline Active Trip & Sync Status
// ---------------------------------------------------------------------------

/**
 * M06: the confirmed offline trip (only when MATCHED + ride_id) plus
 * the real local sync queue. "Sync Now" runs the real sync service.
 */
@Composable
fun MeshTripScreen(offlineVm: OfflineViewModel, navController: NavController) {
    val request by offlineVm.request.collectAsState()
    val context = LocalContext.current
    val container = (context.applicationContext as? KherjaApp)?.container
    val pending by (container?.syncService?.pending?.collectAsState()
        ?: remember { mutableStateOf(emptyList()) })
    val isOnline by (container?.networkMonitor?.isOnline?.collectAsState()
        ?: remember { mutableStateOf(false) })
    val scope = rememberCoroutineScope()
    var synced by remember { mutableStateOf(false) }
    Column(
        modifier = Modifier.fillMaxSize().premiumPageBackground().padding(ScreenPadding)
            .verticalScroll(rememberScrollState())
    ) {
        OfflineBanner()
        Text(stringResource(R.string.stitch_mesh_trip_title), style = MaterialTheme.typography.headlineSmall)
        Spacer(modifier = Modifier.height(CardGap))
        if (request?.isConfirmedBooking == true) {
            val req = request!!
            GlassCard {
                Text(
                    "${req.pickup} → ${req.dropoff}",
                    style = MaterialTheme.typography.titleMedium,
                    color = DarkNavy
                )
                Text(
                    formatDzd(req.proposedFare ?: 0.0),
                    style = MaterialTheme.typography.titleMedium,
                    color = RoyalBlue,
                    modifier = Modifier.padding(top = 4.dp)
                )
                req.confirmationSmsText?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = SecondaryGray, modifier = Modifier.padding(top = 4.dp))
                }
            }
        } else {
            BubuCard {
                Text(
                    stringResource(R.string.stitch_mesh_no_trip),
                    style = MaterialTheme.typography.bodyMedium
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            BubuSecondaryButton(
                text = stringResource(R.string.offline_check_status),
                onClick = { request?.let { offlineVm.checkStatus(it.id) } },
                enabled = request != null
            )
        }
        Spacer(modifier = Modifier.height(CardGap))
        BubuCard(
            onClick = { navController.navigate(Routes.SYNC_LIST) }
        ) {
            Text(stringResource(R.string.stitch_mesh_event_queue), style = MaterialTheme.typography.titleSmall)
            Text(
                stringResource(R.string.stitch_mesh_queue_body),
                style = MaterialTheme.typography.bodySmall,
                color = SecondaryGray,
                modifier = Modifier.padding(top = 4.dp)
            )
            Spacer(modifier = Modifier.height(8.dp))
            if (pending.isEmpty()) {
                Text(stringResource(R.string.stitch_mesh_none_pending), style = MaterialTheme.typography.bodySmall, color = SecondaryGray)
            } else {
                pending.forEach { record ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
                    ) {
                        Text(record.operation.raw, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                        SyncStateBadge(record.syncState)
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(CardGap))
        BubuPrimaryButton(
            text = stringResource(R.string.stitch_mesh_sync_now),
            onClick = {
                scope.launch {
                    container?.syncService?.syncAll()
                    synced = true
                }
            },
            enabled = isOnline
        )
        if (synced) {
            Spacer(modifier = Modifier.height(8.dp))
            BubuFeedbackBanner(kind = BubuFeedbackKind.Success, message = stringResource(R.string.sync_none_pending))
        }
    }
}

// ---------------------------------------------------------------------------
// M07 — BUBU SOS Emergency & Delivery
// ---------------------------------------------------------------------------

/**
 * M07: real emergency actions only. SOS opens the SMS composer to the
 * user's own stored emergency contacts (with a live GPS fix when one
 * is available, otherwise without coordinates — never invented);
 * delivery is reported as "opened in SMS app", never as confirmed by
 * the carrier. Calls go through the dialler (14 / 17 / 1548).
 */
@Composable
fun MeshSosScreen(navController: NavController) {
    val context = LocalContext.current
    val container = (context.applicationContext as? KherjaApp)?.container
    val scope = rememberCoroutineScope()
    var contacts by remember { mutableStateOf(loadEmergencyContacts(context)) }
    var sosSent by remember { mutableStateOf(false) }
    var sosCancelled by remember { mutableStateOf(false) }
    var locationText by remember { mutableStateOf<String?>(null) }
    val enabledContacts = contacts.filter { it.sosEnabled }
    Column(
        modifier = Modifier.fillMaxSize().premiumPageBackground().padding(ScreenPadding)
            .verticalScroll(rememberScrollState())
    ) {
        OfflineBanner()
        Text(stringResource(R.string.stitch_sos_title), style = MaterialTheme.typography.headlineSmall)
        Text(
            stringResource(R.string.stitch_sos_body),
            style = MaterialTheme.typography.bodyMedium,
            color = SecondaryGray,
            modifier = Modifier.padding(top = 4.dp)
        )
        Spacer(modifier = Modifier.height(CardGap))
        GlassCard {
            Text(stringResource(R.string.stitch_sos_status), style = MaterialTheme.typography.titleMedium, color = DarkNavy)
            Text(
                stringResource(R.string.stitch_sos_status_body),
                style = MaterialTheme.typography.bodySmall,
                color = SecondaryGray,
                modifier = Modifier.padding(top = 4.dp)
            )
            Row(modifier = Modifier.padding(top = 8.dp)) {
                KherjaStatusPill(
                    text = if (sosSent) stringResource(R.string.stitch_sos_sent) else stringResource(R.string.stitch_sos_pending_tap),
                    color = if (sosSent) PremiumSuccessGreen else PremiumAmber
                )
            }
        }
        Spacer(modifier = Modifier.height(CardGap))
        BubuPrimaryButton(
            text = stringResource(R.string.stitch_sos_send),
            onClick = {
                // Reload from storage at tap time: the contacts screen
                // may have changed the list while this screen was paused.
                contacts = loadEmergencyContacts(context)
                val freshEnabled = contacts.filter { it.sosEnabled }
                if (freshEnabled.isEmpty()) {
                    navController.navigate(Routes.MESH_CONTACTS)
                    return@BubuPrimaryButton
                }
                scope.launch {
                    val loc = try {
                        container?.locationService?.requestCurrentLocation()
                    } catch (e: Exception) {
                        null
                    }
                    locationText = loc?.let {
                        "https://maps.google.com/?q=${it.latitude},${it.longitude}"
                    }
                    val body = buildString {
                        append("BUBU SOS — I need help.")
                        locationText?.let { append(" My location: $it") }
                        append(" Time: ${java.text.SimpleDateFormat("HH:mm", java.util.Locale.getDefault()).format(java.util.Date())}.")
                    }
                    val uri = "smsto:" + freshEnabled.joinToString(";") { it.phone }
                    val intent = Intent(Intent.ACTION_SENDTO, Uri.parse(uri)).apply {
                        putExtra("sms_body", body)
                    }
                    context.startActivity(intent)
                    sosSent = true
                    sosCancelled = false
                }
            }
        )
        if (sosSent) {
            Spacer(modifier = Modifier.height(8.dp))
            BubuFeedbackBanner(kind = BubuFeedbackKind.Info, message = stringResource(R.string.stitch_sos_sent))
        }
        if (sosCancelled) {
            Spacer(modifier = Modifier.height(8.dp))
            BubuFeedbackBanner(kind = BubuFeedbackKind.Info, message = stringResource(R.string.stitch_sos_cancelled))
        }
        Spacer(modifier = Modifier.height(8.dp))
        BubuSecondaryButton(
            text = stringResource(R.string.stitch_sos_cancel),
            onClick = {
                sosCancelled = true
                sosSent = false
            }
        )
        Spacer(modifier = Modifier.height(CardGap))
        if (enabledContacts.isEmpty()) {
            BubuCard {
                Text(stringResource(R.string.stitch_sos_no_contacts), style = MaterialTheme.typography.bodyMedium)
            }
            Spacer(modifier = Modifier.height(8.dp))
            BubuSecondaryButton(
                text = stringResource(R.string.stitch_sos_add_contacts),
                onClick = { navController.navigate(Routes.MESH_CONTACTS) }
            )
        } else {
            Text(stringResource(R.string.stitch_sos_sms), style = MaterialTheme.typography.titleMedium)
            enabledContacts.forEach { c ->
                BubuCard(modifier = Modifier.padding(top = 8.dp)) {
                    Text(c.name, style = MaterialTheme.typography.titleSmall)
                    Text(c.phone, style = MaterialTheme.typography.bodySmall, color = SecondaryGray)
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            BubuSecondaryButton(
                text = stringResource(R.string.stitch_contacts_title),
                onClick = { navController.navigate(Routes.MESH_CONTACTS) }
            )
        }
        Spacer(modifier = Modifier.height(CardGap))
        Text(stringResource(R.string.stitch_sos_body), style = MaterialTheme.typography.bodySmall, color = SecondaryGray)
        Spacer(modifier = Modifier.height(8.dp))
        BubuSecondaryButton(
            text = stringResource(R.string.stitch_sos_police),
            onClick = { context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:1548"))) }
        )
        Spacer(modifier = Modifier.height(8.dp))
        BubuSecondaryButton(
            text = stringResource(R.string.stitch_sos_civil),
            onClick = { context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:14"))) }
        )
        Spacer(modifier = Modifier.height(8.dp))
        BubuSecondaryButton(
            text = stringResource(R.string.stitch_sos_gendarmerie),
            onClick = { context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:17"))) }
        )
    }
}

// ---------------------------------------------------------------------------
// M08 — Emergency Contacts & Sharing
// ---------------------------------------------------------------------------

/** M08: the user's own emergency contacts, stored on this phone only. */
@Composable
fun MeshContactsScreen() {
    val context = LocalContext.current
    var contacts by remember { mutableStateOf(loadEmergencyContacts(context)) }
    var name by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var saved by remember { mutableStateOf(false) }
    fun persist(next: List<EmergencyContact>) {
        contacts = next
        saveEmergencyContacts(context, next)
    }
    LazyColumn(modifier = Modifier.fillMaxSize().premiumPageBackground().padding(ScreenPadding)) {
        item {
            OfflineBanner()
            Text(stringResource(R.string.stitch_contacts_title), style = MaterialTheme.typography.headlineSmall)
            Spacer(modifier = Modifier.height(CardGap))
            BubuCard {
                Text(stringResource(R.string.stitch_contacts_share), style = MaterialTheme.typography.titleMedium)
                Text(
                    stringResource(R.string.stitch_contacts_share_body),
                    style = MaterialTheme.typography.bodySmall,
                    color = SecondaryGray,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }
            Spacer(modifier = Modifier.height(CardGap))
            if (contacts.isEmpty()) {
                Text(stringResource(R.string.stitch_contacts_empty), color = SecondaryGray)
            }
        }
        items(contacts, key = { it.phone }) { contact ->
            BubuCard(modifier = Modifier.padding(vertical = 6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(contact.name, style = MaterialTheme.typography.titleSmall)
                        Text(contact.phone, style = MaterialTheme.typography.bodySmall, color = SecondaryGray)
                        Text(
                            stringResource(R.string.stitch_contacts_enabled),
                            style = MaterialTheme.typography.labelSmall,
                            color = if (contact.sosEnabled) PremiumSuccessGreen else SecondaryGray
                        )
                    }
                    Switch(
                        checked = contact.sosEnabled,
                        onCheckedChange = { enabled ->
                            persist(contacts.map { if (it.phone == contact.phone) it.copy(sosEnabled = enabled) else it })
                        }
                    )
                }
                Row(modifier = Modifier.padding(top = 8.dp)) {
                    BubuSecondaryButton(
                        text = stringResource(R.string.stitch_contacts_call),
                        onClick = {
                            context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:${contact.phone}")))
                        },
                        modifier = Modifier.weight(1f).padding(end = 4.dp)
                    )
                    BubuSecondaryButton(
                        text = stringResource(R.string.common_cancel),
                        onClick = { persist(contacts.filterNot { it.phone == contact.phone }) },
                        modifier = Modifier.weight(1f).padding(start = 4.dp)
                    )
                }
            }
        }
        item {
            Spacer(modifier = Modifier.height(CardGap))
            BubuCard {
                OutlinedTextField(
                    value = name, onValueChange = { name = it },
                    label = { Text(stringResource(R.string.stitch_contacts_name)) },
                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
                )
                OutlinedTextField(
                    value = phone, onValueChange = { phone = it.filter { c -> c.isDigit() || c == '+' }.take(15) },
                    label = { Text(stringResource(R.string.stitch_contacts_phone)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
                )
                BubuPrimaryButton(
                    text = stringResource(R.string.stitch_contacts_add),
                    onClick = {
                        persist(contacts + EmergencyContact(name.trim(), phone.trim(), true))
                        name = ""
                        phone = ""
                        saved = true
                    },
                    enabled = name.isNotBlank() && phone.length >= 9
                )
            }
            if (saved) {
                Spacer(modifier = Modifier.height(8.dp))
                BubuFeedbackBanner(kind = BubuFeedbackKind.Success, message = stringResource(R.string.stitch_contacts_saved))
            }
        }
    }
}
