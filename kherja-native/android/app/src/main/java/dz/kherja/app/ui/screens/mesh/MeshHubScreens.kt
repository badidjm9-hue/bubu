package dz.kherja.app.ui.screens.mesh

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dz.kherja.app.R
import dz.kherja.app.mesh.ble.MeshRadioStatus
import dz.kherja.app.ui.glass.BubuButton
import dz.kherja.app.ui.glass.BubuColor
import dz.kherja.app.ui.glass.BubuIcon
import dz.kherja.app.ui.glass.BubuIllustration
import dz.kherja.app.ui.glass.BubuSwitch
import dz.kherja.app.ui.glass.BubuType
import dz.kherja.app.ui.glass.Text
import dz.kherja.app.ui.glass.bubuShadow
import dz.kherja.app.ui.glass.pressScale
import java.util.Locale

/** Callbacks for m01. All optional so previews/snapshots can pass nothing. */
data class PassengerHubActions(
    val onBack: () -> Unit = {},
    val onSos: () -> Unit = {},
    val onInspectNodes: () -> Unit = {},
    val onRelayConsent: (Boolean) -> Unit = {},
    val onVehicle: (MeshVehicle) -> Unit = {},
    val onDestination: (String) -> Unit = {},
    val onFare: (Int) -> Unit = {},
    val onBroadcast: () -> Unit = {},
    val onOpenQueue: () -> Unit = {},
    val onOpenRequest: (String) -> Unit = {},
    val onFixRadio: () -> Unit = {},
)

internal fun coord(v: Double) = String.format(Locale.US, "%.3f", v)
internal fun money(v: Int) = String.format(Locale.US, "%,d", v).replace(',', ' ')

/** m01 — Passenger offline mesh hub (design-reference/png/m01_passenger_offline_mesh_hub.png). */
@Composable
fun PassengerMeshHubContent(s: PassengerHubState, a: PassengerHubActions = PassengerHubActions()) {
    MeshPage(header = {
        MeshHeader(stringResource(R.string.mesh_hub_title), a.onBack,
            subtitle = stringResource(if (s.online) R.string.mesh_hub_sub_online else R.string.mesh_hub_sub_offline),
            trailing = { SosButton(a.onSos) })
    }) {
        // ---- readiness card
        MeshCard(gap = 12.dp) {
            SpacerRow {
                val (chip, tone) = radioChip(s.radio, s.online)
                MeshChip(chip, tone, icon = if (s.online) "bluetooth_searching" else "wifi_off", hPad = 12.dp, modifier = Modifier.weight(1f, fill = false))
                HSpace(8.dp)
                Text(stringResource(R.string.mesh_signed_badge), style = BubuType.mono.copy(color = BubuColor.TextSecondary), maxLines = 1)
            }
            Text(stringResource(R.string.mesh_hub_body), style = bodyMd)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                InnerPanel(Modifier.weight(1f), gap = 0.dp) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(bottom = 4.dp)) {
                        BubuIcon("my_location", size = 16.dp, tint = BubuColor.Blue)
                        Text(stringResource(R.string.mesh_gps_fix), style = labelSm.copy(color = BubuColor.Blue, fontSize = 13.sp))
                    }
                    if (s.gps != null) {
                        Text("${coord(s.gps.lat)}, ${coord(s.gps.lng)}", style = labelMd)
                        Text(stringResource(R.string.mesh_gps_accuracy, s.gps.accuracyM), style = bodySm)
                    } else Text(stringResource(R.string.mesh_gps_none), style = bodySm)
                }
                InnerPanel(Modifier.weight(1f).pressScale(a.onInspectNodes), gap = 0.dp) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(bottom = 4.dp)) {
                        BubuIcon("bluetooth_searching", size = 16.dp, tint = BubuColor.Burgundy)
                        Text(stringResource(R.string.mesh_ble_relays), style = labelSm.copy(color = BubuColor.Burgundy, fontSize = 13.sp))
                    }
                    Text(stringResource(R.string.mesh_nearby, s.peers), style = labelMd)
                    Text(stringResource(R.string.mesh_inspect), style = bodySm.copy(color = BubuColor.Blue))
                }
            }
            RadioBlocker(s.radio, a.onFixRadio)
        }

        // ---- consent toggle
        MeshCard(aquaShadow = false) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(stringResource(R.string.mesh_relay_title), style = labelLg)
                    Text(stringResource(R.string.mesh_relay_body), style = bodySm)
                }
                val desc = stringResource(R.string.mesh_relay_title)
                BubuSwitch(s.relayConsent, a.onRelayConsent, Modifier.semantics { contentDescription = desc; role = Role.Switch })
            }
        }

        // ---- composer
        MeshCard(alpha = 0.95f, gap = 14.dp) {
            Text(stringResource(R.string.mesh_request_title), style = headlineSm)
            InnerPanel(gap = 8.dp) {
                SpacerRow {
                    Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Box(Modifier.size(10.dp).background(BubuColor.Blue, CircleShape))
                        val here = s.pickupLabel ?: stringResource(R.string.mesh_pickup_here)
                        Text(if (s.gps != null) stringResource(R.string.mesh_pickup_gps, here) else here, style = bodyMd, maxLines = 1)
                    }
                    if (s.gps != null) Text("±${s.gps.accuracyM} m", style = labelSm.copy(color = BubuColor.Blue))
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(Modifier.size(10.dp).background(BubuColor.Burgundy, CircleShape))
                    Box(Modifier.weight(1f)) {
                        if (s.destination.isEmpty()) Text(stringResource(R.string.mesh_dest_hint), style = bodyMd.copy(color = BubuColor.TextTertiary), maxLines = 1)
                        BasicTextField(s.destination, { a.onDestination(it.take(80)) }, singleLine = true, textStyle = bodyMd,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done), modifier = Modifier.fillMaxWidth())
                    }
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                VehicleCard(stringResource(R.string.mesh_car), "photo_tile_car", s.vehicle == MeshVehicle.CAR, s.fareDzd, Modifier.weight(1f)) { a.onVehicle(MeshVehicle.CAR) }
                VehicleCard(stringResource(R.string.mesh_moto), "photo_tile_scooter", s.vehicle == MeshVehicle.MOTO, s.fareDzd, Modifier.weight(1f)) { a.onVehicle(MeshVehicle.MOTO) }
            }
            FareRow(s.fareDzd, a.onFare)
            BubuButton(stringResource(R.string.mesh_broadcast), a.onBroadcast, enabled = s.canBroadcast, loading = s.busy, leadingIcon = "cell_tower")
        }

        // ---- sync queue shortcut
        MeshCard(alpha = 0.85f, aquaShadow = false, onClick = a.onOpenQueue) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(Modifier.size(40.dp).background(BubuColor.LightBlue, RoundedCornerShape(16.dp)), contentAlignment = Alignment.Center) {
                    BubuIcon("sync", size = 20.dp, tint = BubuColor.OnLightBlue)
                }
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.mesh_sync_queue_title), style = labelLg)
                    Text(stringResource(R.string.mesh_pending_events, s.pendingEvents), style = bodySm)
                }
                Chevron()
            }
        }

        // ---- own requests with honest states
        if (s.outbox.isNotEmpty()) {
            Text(stringResource(R.string.mesh_outbox_title), style = labelLg, modifier = Modifier.padding(top = 4.dp))
            s.outbox.forEach { r ->
                MeshCard(aquaShadow = false, gap = 6.dp, onClick = { a.onOpenRequest(r.messageId) }) {
                    SpacerRow {
                        Text(typeLabel(r.type), style = labelMd, modifier = Modifier.weight(1f))
                        Text(MeshUiMapper.shortMsg(r.messageId), style = BubuType.mono.copy(color = BubuColor.Blue, fontSize = 12.sp))
                    }
                    MeshChip(stateLabel(r.state, r.relayedCount, r.failureReason), stateTone(r.state))
                }
            }
        }
        NoticeCard(stringResource(R.string.mesh_os_title), stringResource(R.string.mesh_honesty))
    }
}

@Composable
private fun VehicleCard(name: String, art: String, selected: Boolean, fare: Int, modifier: Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(20.dp)
    val m = modifier
        .background(if (selected) BubuColor.LightBlue.copy(alpha = 0.5f) else Color.White, shape)
        .border(if (selected) 2.dp else 1.dp, if (selected) BubuColor.Blue else BubuColor.OutlineVariant.copy(alpha = 0.5f), shape)
        .pressScale(onClick).semantics { role = Role.RadioButton; stateDescription = if (selected) "selected" else "" }
        .padding(10.dp)
    Row(m, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.size(36.dp).clip(RoundedCornerShape(8.dp))) { BubuIllustration(art, Modifier.size(36.dp), ContentScale.Crop) }
        Column {
            Text(name, style = labelMd, maxLines = 1)
            Text(if (fare > 0) stringResource(R.string.mesh_dzd, money(fare)) else stringResource(R.string.mesh_set_fare), style = bodySm, maxLines = 1)
        }
    }
}

/** Passenger-set fare (offline there is no server estimate — never invent one). Steps of 50 DZD. */
@Composable
private fun FareRow(fare: Int, onFare: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(stringResource(R.string.mesh_fare_label), style = labelMd.copy(color = BubuColor.TextSecondary), modifier = Modifier.weight(1f))
        RoundIcon("remove", { onFare((fare - 50).coerceAtLeast(0)) }, stringResource(R.string.mesh_fare_minus), size = 36.dp)
        Text(if (fare > 0) stringResource(R.string.mesh_dzd, money(fare)) else "—", style = labelLg, textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = 4.dp))
        RoundIcon("add", { onFare((fare + 50).coerceAtMost(20_000)) }, stringResource(R.string.mesh_fare_plus), size = 36.dp)
    }
}

@Composable
internal fun RadioBlocker(r: MeshRadioStatus, onFix: () -> Unit) {
    val (text, action) = when (r) {
        MeshRadioStatus.PERMISSION_DENIED -> stringResource(R.string.mesh_status_permission) to stringResource(R.string.mesh_fix_permission)
        MeshRadioStatus.BLUETOOTH_OFF -> stringResource(R.string.mesh_status_bt_off) to stringResource(R.string.mesh_fix_bt)
        MeshRadioStatus.LOCATION_OFF -> stringResource(R.string.mesh_status_location_off) to stringResource(R.string.mesh_fix_location)
        MeshRadioStatus.STOPPED, MeshRadioStatus.CONSENT_REQUIRED, MeshRadioStatus.ERROR -> stringResource(R.string.mesh_status_stopped) to stringResource(R.string.mesh_start_relay)
        else -> return
    }
    RadioFixRow(text, action, onFix)
}

// ============================================================================ m02
data class DriverHubActions(
    val onBack: () -> Unit = {},
    val onSos: () -> Unit = {},
    val onAccepting: (Boolean) -> Unit = {},
    val onRelaying: (Boolean) -> Unit = {},
    val onPeers: () -> Unit = {},
    val onReview: (String) -> Unit = {},
    val onEventLog: () -> Unit = {},
    val onFixRadio: () -> Unit = {},
)

/** m02 — Driver offline mesh hub (design-reference/png/m02_driver_offline_mesh_hub.png). */
@Composable
fun DriverMeshHubContent(s: DriverHubState, a: DriverHubActions = DriverHubActions()) {
    Box(Modifier.fillMaxSize().background(BubuColor.Background)) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 40.dp)) {
            // navy → primary → aqua header, rounded-b-xl
            val headerShape = RoundedCornerShape(bottomStart = 24.dp, bottomEnd = 24.dp)
            Column(
                Modifier.fillMaxWidth().bubuShadow(y = 18.dp, blur = 40.dp, shape = headerShape, color = BubuColor.Aqua, alpha = 0.35f)
                    .background(Brush.linearGradient(listOf(BubuColor.NavyDeep, BubuColor.Blue, BubuColor.Blue)), headerShape)
                    .statusBarsPadding().padding(start = 16.dp, end = 16.dp, top = 24.dp, bottom = 28.dp)
            ) {
                Row(Modifier.fillMaxWidth().padding(bottom = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                    RoundIcon("arrow_back", a.onBack, stringResource(R.string.mesh_back), tint = Color.White, mirror = true, size = 40.dp, glassOnDark = true)
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(stringResource(R.string.mesh_driver_title), style = headlineSm.copy(color = Color.White), maxLines = 1)
                        Text(stringResource(R.string.mesh_driver_sub), style = labelSm.copy(color = Color.White.copy(alpha = 0.9f)))
                    }
                    SosButton(a.onSos, size = 40.dp)
                }
                Row(
                    Modifier.fillMaxWidth().background(BubuColor.NavyDeep.copy(alpha = 0.4f), CardShape).border(1.dp, BubuColor.Hairline.copy(alpha = 0.25f), CardShape).padding(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Stat(stringResource(R.string.mesh_stat_peers), s.peers, Modifier.weight(1f))
                    Stat(stringResource(R.string.mesh_stat_relayed), s.relayed, Modifier.weight(1f))
                    Stat(stringResource(R.string.mesh_stat_queue), s.syncQueue, Modifier.weight(1f))
                }
            }
            Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                MeshCard(aquaShadow = false) {
                    ToggleChipRow(stringResource(R.string.mesh_accept_title), stringResource(R.string.mesh_accept_body), s.accepting,
                        stringResource(R.string.mesh_active), stringResource(R.string.mesh_off), ChipTone.SUCCESS, big = true) { a.onAccepting(!s.accepting) }
                    Box(Modifier.fillMaxWidth().height(1.dp).background(BubuColor.OutlineVariant.copy(alpha = 0.4f)))
                    ToggleChipRow(stringResource(R.string.mesh_relay_others_title), stringResource(R.string.mesh_rate_limit), s.relaying,
                        stringResource(R.string.mesh_opted_in), stringResource(R.string.mesh_opted_out), ChipTone.INFO, big = false) { a.onRelaying(!s.relaying) }
                    RadioBlocker(s.radio, a.onFixRadio)
                }
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SpacerRow {
                        Text(stringResource(R.string.mesh_relayed_requests, s.requests.size), style = headlineSm, modifier = Modifier.weight(1f))
                        Text(stringResource(R.string.mesh_ble_peers), style = labelMd.copy(color = BubuColor.Blue), modifier = Modifier.pressScale(a.onPeers))
                    }
                    if (s.requests.isEmpty()) Text(stringResource(R.string.mesh_no_requests), style = bodySm)
                    s.requests.forEach { r -> RelayedRequestCard(r, s.now) { a.onReview(r.messageId) } }
                }
                Row(
                    Modifier.fillMaxWidth().background(BubuColor.SurfaceLow, CardShape).border(1.dp, BubuColor.OutlineVariant.copy(alpha = 0.4f), CardShape)
                        .pressScale(a.onEventLog).padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    BubuIcon("database", size = 20.dp, tint = BubuColor.Blue)
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.mesh_event_log), style = labelMd)
                        Text(stringResource(R.string.mesh_event_log_body), style = bodySm)
                    }
                    Chevron()
                }
                NoticeCard(stringResource(R.string.mesh_os_title), stringResource(R.string.mesh_honesty))
            }
        }
    }
}

@Composable
private fun Stat(label: String, value: Int, modifier: Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, style = bodySm.copy(color = Color.White.copy(alpha = 0.85f)), maxLines = 1)
        Text(value.toString(), style = BubuType.title.copy(color = Color.White))
    }
}

@Composable
private fun ToggleChipRow(title: String, body: String, on: Boolean, onText: String, offText: String, tone: ChipTone, big: Boolean, onToggle: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(Modifier.weight(1f)) {
            Text(title, style = if (big) labelLg else labelMd)
            Text(body, style = bodySm)
        }
        MeshChip(if (on) onText else offText, if (on) tone else ChipTone.NEUTRAL,
            modifier = Modifier.clip(PillShape).pressScale(onToggle).semantics { role = Role.Switch; stateDescription = if (on) onText else offText }, hPad = 12.dp, vPad = 6.dp)
    }
}

@Composable
internal fun RelayedRequestCard(r: RelayedRequestUi, now: Long, onReview: () -> Unit) {
    MeshCard(alpha = 0.95f, modifier = Modifier.meshRadar()) {
        SpacerRow {
            MeshChip(stringResource(R.string.mesh_hops_ttl, r.hops, MeshUiMapper.ttl(r.expiresAt, now)), ChipTone.BURGUNDY, icon = "hub")
            Text(stringResource(R.string.mesh_dzd, money(r.fareDzd)), style = labelLg.copy(color = BubuColor.Blue))
        }
        Column {
            Text("${r.pickupLabel ?: "GPS"} → ${r.destination}", style = labelLg, maxLines = 2)
            val v = vehicleLabel(r.vehicle)
            Text(if (r.accuracyM != null) stringResource(R.string.mesh_req_meta, v, r.accuracyM) else stringResource(R.string.mesh_req_meta_nogps, v), style = bodySm)
        }
        BubuButton(stringResource(R.string.mesh_review_offer), onReview, height = 48.dp)
    }
}

@Composable
internal fun vehicleLabel(v: String) = when (v) {
    "car" -> stringResource(R.string.mesh_car)
    "motorcycle" -> stringResource(R.string.mesh_moto)
    else -> v
}
