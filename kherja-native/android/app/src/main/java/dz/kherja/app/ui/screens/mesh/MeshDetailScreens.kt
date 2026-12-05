package dz.kherja.app.ui.screens.mesh

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dz.kherja.app.R
import dz.kherja.app.mesh.ble.MeshPeerInfo
import dz.kherja.app.mesh.ble.MeshRadioStatus
import dz.kherja.app.mesh.core.MeshRequestState
import dz.kherja.app.ui.glass.BubuButton
import dz.kherja.app.ui.glass.BubuButtonStyle
import dz.kherja.app.ui.glass.BubuColor
import dz.kherja.app.ui.glass.BubuIcon
import dz.kherja.app.ui.glass.BubuType
import dz.kherja.app.ui.glass.Text

// ============================================================================ m03
data class DiscoveryActions(val onBack: () -> Unit = {}, val onRescan: () -> Unit = {}, val onFixRadio: () -> Unit = {})

/** m03 — BLE relay discovery: anonymous rotating ids + RSSI only (design-reference/png/m03_ble_discovery_relay_devices.png). */
@Composable
fun MeshDiscoveryContent(s: DiscoveryState, a: DiscoveryActions = DiscoveryActions()) {
    MeshPage(header = {
        MeshHeader(stringResource(R.string.mesh_disc_title), a.onBack, trailing = {
            RoundIcon("refresh", a.onRescan, stringResource(R.string.mesh_rescan), fill = BubuColor.Blue, tint = Color.White)
        })
    }) {
        MeshCard {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(Modifier.size(44.dp).background(BubuColor.LightBlue, CircleShape), contentAlignment = Alignment.Center) {
                    BubuIcon("bluetooth_connected", size = 22.dp, tint = BubuColor.OnLightBlue)
                }
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.mesh_scanner_title), style = labelLg)
                    Text(stringResource(R.string.mesh_scanner_body), style = bodySm)
                }
                val running = s.radio == MeshRadioStatus.RUNNING
                MeshChip(stringResource(if (running) R.string.mesh_scanning else R.string.mesh_paused), if (running) ChipTone.SUCCESS else ChipTone.NEUTRAL)
            }
            RadioBlocker(s.radio, a.onFixRadio)
        }
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(stringResource(R.string.mesh_nodes, s.peers.size), style = labelLg)
            if (s.peers.isEmpty()) Text(stringResource(R.string.mesh_no_nodes), style = bodySm)
            s.peers.forEach { NodeRow(it) }
        }
        NoticeCard(stringResource(R.string.mesh_os_title), stringResource(R.string.mesh_os_body))
    }
}

@Composable
private fun NodeRow(p: MeshPeerInfo) {
    MeshCard(aquaShadow = false, padding = 14.dp) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            val (bg, fg, icon) = when {
                p.driver -> Triple(BubuColor.LightBurgundy, BubuColor.OnLightBurgundy, "local_taxi")
                p.platform == "ios" -> Triple(BubuColor.LightBlue, BubuColor.OnLightBlue, "devices")
                else -> Triple(BubuColor.LightBlue, BubuColor.OnLightBlue, "devices")
            }
            Box(Modifier.size(36.dp).background(bg, RoundedCornerShape(16.dp)), contentAlignment = Alignment.Center) { BubuIcon(icon, size = 18.dp, tint = fg) }
            Column(Modifier.weight(1f)) {
                Text(p.label, style = BubuType.mono.copy(fontSize = 15.sp, color = BubuColor.TextPrimary))
                val role = stringResource(when { p.driver -> R.string.mesh_node_driver; p.relay -> R.string.mesh_node_relay; else -> R.string.mesh_node_norelay })
                val platform = stringResource(when (p.platform) { "ios" -> R.string.mesh_ios; "android" -> R.string.mesh_android; else -> R.string.mesh_platform_unknown })
                Text(stringResource(R.string.mesh_node_line, role, p.rssi, platform), style = bodySm, maxLines = 2)
            }
            when (p.signal) {
                MeshPeerInfo.Signal.STRONG -> MeshChip(stringResource(R.string.mesh_strong), ChipTone.SUCCESS, vPad = 2.dp)
                MeshPeerInfo.Signal.FAIR -> MeshChip(stringResource(R.string.mesh_fair), ChipTone.WARNING, vPad = 2.dp)
                MeshPeerInfo.Signal.WEAK -> MeshChip(stringResource(R.string.mesh_weak), ChipTone.NEUTRAL, vPad = 2.dp)
            }
        }
    }
}

// ============================================================================ m04
data class ProgressActions(val onBack: () -> Unit = {}, val onCancel: () -> Unit = {}, val onConfirm: () -> Unit = {}, val onOpenOnline: (String) -> Unit = {})

/** m04 — Multi-hop progress for one own request (design-reference/png/m04_multi_hop_request_progress.png). Only observable facts. */
@Composable
fun MeshProgressContent(s: ProgressState, a: ProgressActions = ProgressActions()) {
    MeshPage(header = {
        MeshHeader(stringResource(R.string.mesh_hop_title), a.onBack, trailing = {
            MeshChip(stringResource(R.string.mesh_hops_of, s.hops, s.maxHops), ChipTone.INFO, mono = true, hPad = 12.dp)
        })
    }) {
        MeshCard {
            SpacerRow {
                Text(MeshUiMapper.shortMsg(s.row.messageId), style = BubuType.mono.copy(color = BubuColor.Blue, fontSize = 16.sp))
                if (!s.row.state.terminal) MeshChip(stringResource(R.string.mesh_ttl, MeshUiMapper.ttl(s.row.expiresAt, s.now)), ChipTone.WARNING, vPad = 2.dp)
                else MeshChip(stateLabel(s.row.state, s.row.relayedCount, s.row.failureReason), stateTone(s.row.state), vPad = 2.dp)
            }
            Text(stringResource(R.string.mesh_hop_body), style = bodySm)
        }
        MeshCard(aquaShadow = false, gap = 14.dp) {
            Text(stringResource(R.string.mesh_relay_path), style = labelLg)
            PathRow("A", BubuColor.Blue, Color.White, stringResource(R.string.mesh_path_origin), stringResource(R.string.mesh_path_origin_sub, s.pickupLabel), Done.OK)
            if (s.relays.isEmpty()) {
                PathRow("B", BubuColor.LightBlue, BubuColor.OnLightBlue, stringResource(R.string.mesh_path_waiting), stringResource(R.string.mesh_path_waiting_sub), Done.PENDING)
            } else s.relays.forEachIndexed { i, eph ->
                PathRow(('B' + i).toString(), BubuColor.LightBlue, BubuColor.OnLightBlue, stringResource(R.string.mesh_path_relay, "eph_$eph"), stringResource(R.string.mesh_path_relay_sub), Done.OK)
            }
            val letter = ('B' + maxOf(1, s.relays.size)).toString()
            if (s.driverEph != null) {
                val confirmed = s.row.state == MeshRequestState.WAITING_FOR_SYNC || s.row.state == MeshRequestState.CONFIRMED_BY_BACKEND
                PathRow(letter, BubuColor.Burgundy, Color.White, stringResource(R.string.mesh_path_driver, "drv_${s.driverEph}", s.driverHop ?: 0),
                    stringResource(if (confirmed) R.string.mesh_path_driver_confirmed else R.string.mesh_path_driver_sub), if (confirmed) Done.OK else Done.WAITING_YOU, accent = !confirmed)
            } else {
                PathRow(letter, BubuColor.SurfaceLow, BubuColor.TextSecondary, stringResource(R.string.mesh_path_nodriver), stringResource(R.string.mesh_path_nodriver_sub), Done.PENDING)
            }
        }
        MeshCard(alpha = 0.95f) {
            Text(stringResource(R.string.mesh_confirm_rule), style = bodySm)
            if (s.row.state == MeshRequestState.CONFIRMED_BY_BACKEND && s.row.resourceId != null) {
                BubuButton(stringResource(R.string.mesh_open_online), { a.onOpenOnline(s.row.resourceId) }, height = 48.dp)
            } else if (!s.row.state.terminal) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    BubuButton(stringResource(R.string.mesh_cancel_request), a.onCancel, Modifier.weight(1f), style = BubuButtonStyle.Destructive, height = 48.dp)
                    BubuButton(stringResource(R.string.mesh_confirm_ride), a.onConfirm, Modifier.weight(1f), enabled = s.row.state == MeshRequestState.DRIVER_ACK_RECEIVED, height = 48.dp)
                }
            }
        }
    }
}

private enum class Done { OK, PENDING, WAITING_YOU }

@Composable
private fun PathRow(letter: String, bg: Color, fg: Color, title: String, sub: String, done: Done, accent: Boolean = false) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(Modifier.size(32.dp).background(bg, CircleShape), contentAlignment = Alignment.Center) { Text(letter, style = labelSm.copy(color = fg)) }
        Column(Modifier.weight(1f)) {
            Text(title, style = labelMd)
            Text(sub, style = bodySm.copy(color = if (accent) BubuColor.Burgundy else BubuColor.TextSecondary))
        }
        when (done) {
            Done.OK -> BubuIcon("check_circle", size = 18.dp, tint = BubuColor.Success)
            Done.WAITING_YOU -> BubuIcon("pending", size = 18.dp, tint = BubuColor.Burgundy)
            Done.PENDING -> BubuIcon("schedule", size = 18.dp, tint = BubuColor.TextTertiary)
        }
    }
}

// ============================================================================ m05
data class OfferActions(val onBack: () -> Unit = {}, val onReject: () -> Unit = {}, val onAccept: () -> Unit = {})

/** m05 — Driver reviews a relayed request (design-reference/png/m05_offline_ride_offer_driver_response.png). */
@Composable
fun MeshOfferContent(s: OfferState, a: OfferActions = OfferActions()) {
    val r = s.request
    val bg = Brush.verticalGradient(0f to BubuColor.LightBlue.copy(alpha = 0.7f), 0.45f to BubuColor.Background, 1f to BubuColor.Background)
    Column(Modifier.fillMaxSize().background(bg).statusBarsPadding().verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, top = 24.dp, bottom = 40.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            RoundIcon("arrow_back", a.onBack, stringResource(R.string.mesh_back), mirror = true)
            Text(stringResource(R.string.mesh_offer_title), style = headlineSm, textAlign = TextAlign.Center, modifier = Modifier.weight(1f), maxLines = 1)
            MeshChip(stringResource(R.string.mesh_hops, r.hops), ChipTone.BURGUNDY, hPad = 12.dp)
        }
        Spacer(Modifier.height(170.dp))
        MeshCard(alpha = 0.95f, aquaShadow = false, padding = 20.dp, gap = 16.dp) {
            SpacerRow {
                Column(Modifier.weight(1f)) {
                    Text("${vehicleLabel(r.vehicle)} • ${stringResource(R.string.mesh_cash)}", style = labelSm.copy(color = BubuColor.Blue, fontSize = 13.sp))
                    Text(stringResource(R.string.mesh_dzd, money(r.fareDzd)), style = BubuType.title)
                }
                MeshChip(stringResource(R.string.mesh_sig_valid), ChipTone.SUCCESS, icon = "verified", hPad = 10.dp, vPad = 4.dp)
            }
            InnerPanel(Modifier.fillMaxWidth(), padding = 14.dp, gap = 10.dp) {
                Column {
                    Text(stringResource(R.string.mesh_pickup_offline), style = labelSm.copy(color = BubuColor.TextSecondary, fontSize = 13.sp))
                    val gps = if (r.lat != null && r.lng != null) "${coord(r.lat)}, ${coord(r.lng)}" + (r.accuracyM?.let { " (±$it m)" } ?: "") else null
                    Text(listOfNotNull(r.pickupLabel, gps).joinToString(" • ").ifEmpty { "—" }, style = bodyMd)
                }
                Column {
                    Text(stringResource(R.string.mesh_destination), style = labelSm.copy(color = BubuColor.TextSecondary, fontSize = 13.sp))
                    Text(r.destination, style = bodyMd)
                }
            }
            Text(stringResource(R.string.mesh_offer_note), style = bodySm)
            if (!s.accepted) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    BubuButton(stringResource(R.string.mesh_reject), a.onReject, Modifier.weight(1f), style = BubuButtonStyle.Destructive, height = 48.dp)
                    BubuButton(stringResource(R.string.mesh_accept_offer), a.onAccept, Modifier.weight(1f), height = 48.dp)
                }
            }
        }
        if (s.accepted) {
            Spacer(Modifier.height(16.dp))
            Column(Modifier.fillMaxWidth().background(BubuColor.LightBlue, CardShape).border(1.dp, BubuColor.Blue.copy(alpha = 0.25f), CardShape).padding(16.dp)) {
                Text(stringResource(R.string.mesh_ack_sent_title), style = labelMd.copy(color = BubuColor.OnLightBlue))
                Text(stringResource(R.string.mesh_ack_sent_body), style = bodySm.copy(color = BubuColor.OnLightBlue))
            }
        }
        Spacer(Modifier.height(180.dp))
        Text(stringResource(R.string.mesh_req_id, r.requestId), style = BubuType.mono.copy(color = BubuColor.TextSecondary), textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
    }
}

// ============================================================================ m06
data class TripSyncActions(val onBack: () -> Unit = {}, val onSos: () -> Unit = {}, val onSyncNow: () -> Unit = {})

/** m06 — Offline trip + local event queue (design-reference/png/m06_offline_active_trip_sync_status.png). */
@Composable
fun MeshTripSyncContent(s: TripSyncState, a: TripSyncActions = TripSyncActions()) {
    MeshPage(header = { MeshHeader(stringResource(R.string.mesh_trip_title), a.onBack, trailing = { SosButton(a.onSos) }) }) {
        MeshCard(alpha = 0.95f) {
            val t = s.trip
            SpacerRow {
                MeshChip(stringResource(if (t != null) R.string.mesh_trip_chip else R.string.mesh_trip_none), if (t != null) ChipTone.INFO else ChipTone.NEUTRAL, icon = "directions_car", hPad = 12.dp)
                if (t != null) Text(stringResource(R.string.mesh_fare_cash, money(t.fareDzd)), style = labelLg.copy(color = BubuColor.Blue))
            }
            if (t != null) {
                Column {
                    Text("${t.pickup} → ${t.destination}", style = headlineSm, maxLines = 2)
                    Text(stringResource(R.string.mesh_trip_driver, t.driverEph), style = bodySm)
                }
                Row(Modifier.fillMaxWidth().background(BubuColor.SurfaceLow, InnerShape).border(1.dp, BubuColor.OutlineVariant.copy(alpha = 0.4f), InnerShape).padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.mesh_last_gps), style = labelSm.copy(color = BubuColor.TextSecondary, fontSize = 13.sp))
                        Text(t.lastGps?.let { "${coord(it.lat)}, ${coord(it.lng)}" } ?: "—", style = labelMd)
                    }
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.mesh_acc_time), style = labelSm.copy(color = BubuColor.TextSecondary, fontSize = 13.sp))
                        Text(t.lastGps?.let { "±${it.accuracyM} m" + (it.timeUtc?.let { tm -> " • $tm" } ?: "") } ?: "—", style = labelMd)
                    }
                }
            }
        }
        MeshCard(aquaShadow = false) {
            SpacerRow {
                Text(stringResource(R.string.mesh_event_queue), style = labelLg)
                if (s.pendingCount > 0) MeshChip(stringResource(R.string.mesh_pending_online), ChipTone.WARNING, vPad = 2.dp)
                else MeshChip(stringResource(R.string.mesh_all_synced), ChipTone.SUCCESS, vPad = 2.dp)
            }
            Text(stringResource(R.string.mesh_queue_body), style = bodySm)
            if (s.events.isEmpty()) Text(stringResource(R.string.mesh_queue_empty), style = bodySm)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                s.events.forEach { e ->
                    Row(Modifier.fillMaxWidth().background(BubuColor.SurfaceLow, InnerShape).padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(e.type.name, style = labelMd, maxLines = 1)
                            Text("evt_${e.shortId}", style = BubuType.mono.copy(color = BubuColor.TextSecondary, fontSize = 13.sp), maxLines = 1)
                            if (e.carriedForOthers) Text(stringResource(R.string.mesh_type_carried), style = bodySm.copy(fontSize = 12.sp), maxLines = 1)
                        }
                        val (txt, tone) = when (e.chip) {
                            EventChip.QUEUED -> R.string.mesh_queued to ChipTone.WARNING
                            EventChip.RELAYED -> R.string.mesh_relayed_chip to ChipTone.INFO
                            EventChip.SYNCED -> R.string.mesh_synced to ChipTone.SUCCESS
                            EventChip.EXPIRED -> R.string.mesh_expired_chip to ChipTone.NEUTRAL
                            EventChip.FAILED -> R.string.mesh_failed_chip to ChipTone.DANGER
                        }
                        MeshChip(stringResource(txt), tone, hPad = 8.dp, vPad = 2.dp)
                    }
                }
            }
            BubuButton(stringResource(R.string.mesh_sync_now), a.onSyncNow, enabled = s.online && !s.syncing, loading = s.syncing, height = 48.dp)
            if (!s.online) Text(stringResource(R.string.mesh_sync_offline), style = bodySm, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
        }
    }
}
