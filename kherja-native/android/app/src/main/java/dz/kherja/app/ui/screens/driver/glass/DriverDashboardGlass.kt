package dz.kherja.app.ui.screens.driver.glass

import dz.kherja.app.ui.glass.BubuColor
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import dz.kherja.app.ui.glass.motion.BubuEnterItem
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dz.kherja.app.R
import dz.kherja.app.data.model.DriverApprovalStatus
import dz.kherja.app.ui.glass.*
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.geometry.Offset
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.PaddingValues as NbPaddingValues
import dz.kherja.app.ui.glass.motion.AnimatedAmount
import dz.kherja.app.ui.glass.motion.bubuMotion

// ============================================================================ D18 / D19 / D20 — driver home (Stitch d18_driver_home_dashboard)
data class DriverDashboardState(
    val name: String = "",
    val rating: Double? = null,
    val verified: Boolean = false,
    val todayDzd: Double? = null,
    val weekDzd: Double? = null,
    val ridesToday: Int? = null,
    val commissionWeekDzd: Double? = null,
    val loadingStats: Boolean = false,
    val statsError: Boolean = false,
    val online: Boolean = false,
    val busy: Boolean = false,
    val approval: DriverApprovalStatus = DriverApprovalStatus.APPROVED,
    val rejectionReason: String? = null,
    /** Overdue commission (DZD) when the server blocks the driver; null = not blocked. */
    val commissionBlockedDzd: Double? = null,
    /** Go-online was refused by the server for a reason other than commission / approval. */
    val onlineRefused: Boolean = false,
    val offline: Boolean = false,
    val unread: Int = 0,
    /** Open requests from GET /drivers/requests; null while unknown. */
    val nearbyRequests: Int? = null,
    val zone: String? = null,
    val docsVerified: Boolean = false,
    /** 0 none, 1 an accepted ride is in progress, 2 an accepted delivery / parcel is in progress. */
    val activeJob: Int = 0,
    /** night_dispatch is on: show the Tomorrow's rides entry. */
    val scheduledEntry: Boolean = false,
    /** A commission payment waits for the driver's answer (needs_info): ACTION REQUIRED. */
    val commissionActionRequired: Boolean = false,
    /** Bluetooth mesh is available: the offline card sits on the dashboard itself, not in Profile. */
    val showMesh: Boolean = false,
)

data class DriverDashboardActions(
    val onToggleOnline: () -> Unit = {}, val onBell: () -> Unit = {}, val onRequests: () -> Unit = {}, val onDeliveries: () -> Unit = {},
    val onBalance: () -> Unit = {}, val onProfile: () -> Unit = {}, val onPayCommission: () -> Unit = {}, val onDocuments: () -> Unit = {},
    val onCommissionAction: () -> Unit = {}, val onScheduled: () -> Unit = {}, val onEarnings: () -> Unit = {}, val onRetryStats: () -> Unit = {}, val onResume: () -> Unit = {}, val onMesh: () -> Unit = {},
)


// Night Blue palette of the dark driver screens.
private val NbPanel = Color(0xFFFFFFFF)
private val NbEdge = Color(0xFFE3E7EF)
private val NbMuted = Color(0xFF5B6782)
private val NbGreen = Color(0xFF15803D)
private val NbBg: Brush get() = Brush.verticalGradient(listOf(Color(0xFFFFFFFF), Color(0xFFEEF1F6)))

@Composable
fun DriverDashboardContent(state: DriverDashboardState, actions: DriverDashboardActions, bottomInset: Dp = 112.dp) {
    val blocked = state.commissionBlockedDzd != null
    val approved = state.approval == DriverApprovalStatus.APPROVED
    Box(Modifier.fillMaxSize().background(NbBg)) {
        // the soft diagonal swoosh of the artboard
        androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
            val w = size.width; val h = size.height
            val p = androidx.compose.ui.graphics.Path().apply {
                moveTo(-w * 0.05f, h * 0.66f); cubicTo(w * 0.3f, h * 0.60f, w * 0.65f, h * 0.50f, w * 1.05f, h * 0.39f)
                lineTo(w * 1.05f, h * 0.45f); cubicTo(w * 0.7f, h * 0.56f, w * 0.33f, h * 0.65f, -w * 0.05f, h * 0.75f); close()
            }
            drawPath(p, Brush.linearGradient(listOf(Color.Transparent, BubuColor.BlueSoft.copy(alpha = 0.30f)), start = Offset(0f, h * 0.75f), end = Offset(w, h * 0.4f)))
        }
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = bottomInset), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            item { BubuEnterItem(0) { DashboardHeader(state, actions) } }
            item { BubuEnterItem(1) { Box(Modifier.padding(horizontal = 20.dp)) { OnlineCard(state, actions, blocked, approved) } } }
            item { BubuEnterItem(2) { Box(Modifier.padding(horizontal = 20.dp)) { Notices(state, actions, blocked) } } }
            item { BubuEnterItem(3) { Box(Modifier.padding(horizontal = 20.dp)) { EarningsCard(state, actions) } } }
            item { BubuEnterItem(4) { Box(Modifier.padding(horizontal = 20.dp)) { CommissionCard(state, actions, blocked) } } }
            item {
                BubuEnterItem(5) {
                    Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            ShortcutTile(
                                stringResource(R.string.gd_tile_requests), "directions_car", actions.onRequests, Modifier.weight(1f),
                                sub = when {
                                    !state.online -> stringResource(R.string.gd_tile_requests_offline)
                                    state.nearbyRequests == null -> stringResource(R.string.gd_dash)
                                    state.nearbyRequests == 0 -> stringResource(R.string.gd_tile_requests_none)
                                    else -> stringResource(R.string.gd_tile_requests_nearby, state.nearbyRequests)
                                },
                                subColor = if (state.online && (state.nearbyRequests ?: 0) > 0) NbGreen else NbMuted
                            )
                            if (dz.kherja.app.ui.screens.passenger.glass.LaunchConfig.DELIVERY) ShortcutTile(
                                stringResource(R.string.gd_tile_deliveries), "two_wheeler", actions.onDeliveries, Modifier.weight(1f),
                                sub = stringResource(R.string.gd_tile_deliveries_sub), subColor = NbMuted
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            ShortcutTile(
                                stringResource(R.string.gd_tile_balance), "account_balance_wallet", actions.onBalance, Modifier.weight(1f),
                                sub = stringResource(R.string.gd_tile_balance_sub), subColor = NbMuted
                            )
                            ShortcutTile(
                                stringResource(R.string.gd_tile_profile), "badge", actions.onProfile, Modifier.weight(1f),
                                sub = stringResource(if (state.docsVerified) R.string.gd_tile_docs_ok else R.string.gd_tile_docs_todo),
                                subColor = if (state.docsVerified) NbGreen else Color(0xFFB45309)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DashboardHeader(s: DriverDashboardState, a: DriverDashboardActions) {
    val bellDesc = stringResource(R.string.gd_notifications)
    Row(
        Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 24.dp).padding(top = 16.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Box(Modifier.size(48.dp).clip(CircleShape).background(Brush.radialGradient(listOf(Color(0xFF2A4A93), BubuColor.Navy))), contentAlignment = Alignment.Center) { BubuMark(40.dp) }
        Column(Modifier.weight(1f)) {
            Text(stringResource(R.string.home_hello_small), style = BubuType.label.copy(color = Color(0xFF5B6782)), maxLines = 1)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    s.name.takeIf { it.isNotBlank() } ?: stringResource(R.string.gd_title_driver),
                    style = BubuType.display.copy(color = BubuColor.Navy, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false)
                )
                if (s.verified) BubuIcon("verified", size = 18.dp, tint = BubuColor.Blue, filled = true)
                s.rating?.takeIf { it > 0.0 }?.let { Text("%.1f \u2605".format(java.util.Locale.US, it), style = BubuType.labelMd.copy(color = NbMuted), maxLines = 1) }
            }
        }
        Box(
            Modifier.size(DriverTouchMin).clip(CircleShape).background(NbPanel).border(1.dp, NbEdge, CircleShape).pressScale(a.onBell)
                .semantics { contentDescription = bellDesc; role = Role.Button },
            contentAlignment = Alignment.Center
        ) {
            BubuIcon("notifications", size = 22.dp, tint = BubuColor.Navy)
            if (s.unread > 0) Box(Modifier.align(Alignment.TopEnd).padding(top = 10.dp, end = 10.dp).size(9.dp).clip(CircleShape).background(BubuColor.BurgundySoft).border(2.dp, NbPanel, CircleShape))
        }
    }
}

/** Big status card: green dot, title, zone line and the blue switch that slides with a spring. Blocked / unapproved drivers get a card that leads somewhere useful. */
@Composable
private fun OnlineCard(s: DriverDashboardState, a: DriverDashboardActions, blocked: Boolean, approved: Boolean) {
    val shape = RoundedCornerShape(30.dp)
    val (title, sub, click) = when {
        s.online -> Triple(
            stringResource(R.string.gd_status_online),
            s.zone?.takeIf { it.isNotBlank() }?.let { it + " \u00B7 " + stringResource(R.string.gd_zone_online) } ?: stringResource(R.string.gd_zone_online), a.onToggleOnline
        )
        blocked -> Triple(stringResource(R.string.gd_status_offline), stringResource(R.string.gd_settle_to_go_online), a.onPayCommission)
        !approved -> Triple(stringResource(R.string.gd_status_offline), stringResource(R.string.gd_finish_verification), a.onDocuments)
        else -> Triple(stringResource(R.string.gd_status_offline), stringResource(R.string.gd_go_online), a.onToggleOnline)
    }
    val edge = if (s.online) BubuColor.BlueSoft else NbEdge
    val state = stringResource(if (s.online) R.string.gd_status_online else R.string.gd_status_offline)
    Row(
        Modifier.fillMaxWidth().heightIn(min = 84.dp).clip(shape).background(if (s.online) Color(0xFFEEF1F6) else NbPanel)
            .border(if (s.online) 1.5.dp else 1.dp, edge, shape).alpha(if (s.busy) 0.85f else 1f)
            .pressScale({ if (!s.busy) click() })
            .semantics(mergeDescendants = true) { role = Role.Switch; contentDescription = "$title. $sub"; stateDescription = state }
            .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        StatusDot(s.online)
        Column(Modifier.weight(1f)) {
            Text(title, style = BubuType.section.copy(color = BubuColor.Navy, fontSize = 19.sp, fontWeight = FontWeight.ExtraBold), maxLines = 2)
            Text(sub, style = BubuType.bodySm.copy(color = NbMuted, fontSize = 13.sp), maxLines = 3)
        }
        SpringSwitch(s.online, s.busy)
    }
}

@Composable
private fun StatusDot(online: Boolean) {
    val still = LocalInspectionMode.current || bubuMotion().reduced
    val pulse = if (online && !still) rememberInfiniteTransition(label = "dot").animateFloat(0.15f, 0.35f, infiniteRepeatable(tween(1200), RepeatMode.Reverse), label = "halo").value else 0.2f
    val c = if (online) NbGreen else Color(0xFF5B6782)
    Box(Modifier.size(26.dp), contentAlignment = Alignment.Center) {
        if (online) Box(Modifier.size(26.dp).clip(CircleShape).background(c.copy(alpha = pulse)))
        Box(Modifier.size(14.dp).clip(CircleShape).background(c))
    }
}

/** 60 x 34 blue switch: the white thumb slides with a spring (reduce motion = snaps). Decorative: the card carries the semantics. */
@Composable
private fun SpringSwitch(on: Boolean, busy: Boolean) {
    val m = bubuMotion()
    val x by animateFloatAsState(if (on) 1f else 0f, if (m.reduced) tween(0) else spring(dampingRatio = 0.6f, stiffness = Spring.StiffnessMedium), label = "swX")
    Box(
        Modifier.size(width = 60.dp, height = 34.dp).clip(RoundedCornerShape(17.dp)).background(if (on) BubuColor.Blue else Color(0xFF2B3E66))
    ) {
        Box(
            Modifier.offset(x = 4.dp + 26.dp * x, y = 4.dp).size(26.dp).clip(CircleShape).background(Color.White),
            contentAlignment = Alignment.Center
        ) { if (busy) BubuSpinner(size = 14.dp) }
    }
}

@Composable
private fun EarningsCard(s: DriverDashboardState, a: DriverDashboardActions) {
    val shape = RoundedCornerShape(30.dp)
    Column(
        Modifier.fillMaxWidth().clip(shape).background(Brush.linearGradient(listOf(Color(0xFFFFFFFF), Color(0xFFEEF1F6)))).border(1.dp, NbEdge, shape)
            .pressScale(a.onEarnings).padding(22.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(stringResource(R.string.gd_today_earnings), style = BubuType.label.copy(color = NbMuted), maxLines = 1)
        Box(Modifier.bubuDeblur(s.loadingStats && s.todayDzd == null)) {
            if (s.loadingStats && s.todayDzd == null) SkeletonBox(Modifier.size(width = 170.dp, height = 44.dp), 44.dp)
            else if (s.todayDzd == null) Text(stringResource(R.string.gd_dash), style = BubuType.display.copy(color = BubuColor.Navy, fontSize = 44.sp, fontWeight = FontWeight.ExtraBold))
            else Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AnimatedAmount(s.todayDzd, BubuFormat.number(s.todayDzd.toLong(), bubuLang()), BubuType.display.copy(color = BubuColor.Navy, fontSize = 44.sp, lineHeight = 48.sp, fontWeight = FontWeight.ExtraBold))
                Text(BubuFormat.currency(bubuLang()), style = BubuType.section.copy(color = BubuColor.Blue, fontSize = 22.sp), modifier = Modifier.padding(bottom = 6.dp), maxLines = 1)
            }
        }
        Spacer(Modifier.height(8.dp))
        if (s.statsError) Row(
            Modifier.heightIn(min = DriverTouchMin).pressScale(a.onRetryStats), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            BubuIcon("refresh", size = 18.dp, tint = BubuColor.Navy)
            Text(stringResource(R.string.gd_stats_error), style = BubuType.bodySm.copy(color = BubuColor.Navy))
        } else Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatPill("payments", stringResource(R.string.gd_weekly), s.weekDzd?.let { money(it) }, Modifier.weight(1f))
            StatPill("directions_car", stringResource(R.string.gd_rides), s.ridesToday?.toString(), Modifier.weight(1f))
            StatPill("account_balance_wallet", stringResource(R.string.gd_commission), s.commissionWeekDzd?.let { money(it) }, Modifier.weight(1f))
        }
    }
}

@Composable
private fun StatPill(icon: String, label: String, value: String?, modifier: Modifier) {
    Column(
        modifier.heightIn(min = 56.dp).clip(RoundedCornerShape(16.dp)).background(BubuColor.Navy.copy(alpha = 0.05f)).padding(horizontal = 6.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center
    ) {
        // icon on top, then the amount on its own line (14 sp, may wrap the unit) so "18,400 DZD" never truncates
        BubuIcon(icon, size = 16.dp, tint = BubuColor.Blue)
        Text(value ?: stringResource(R.string.gd_dash), style = BubuType.label.copy(color = BubuColor.Navy, fontWeight = FontWeight.Bold, fontSize = 14.sp, lineHeight = 17.sp), maxLines = 2, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        Text(label, style = BubuType.labelSm.copy(color = NbMuted), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun CommissionCard(s: DriverDashboardState, a: DriverDashboardActions, blocked: Boolean) {
    val shape = RoundedCornerShape(26.dp)
    val amount = (s.commissionBlockedDzd ?: s.commissionWeekDzd)?.let { money(it) } ?: stringResource(R.string.gd_dash)
    Row(
        Modifier.fillMaxWidth().heightIn(min = 84.dp).clip(shape).background(NbPanel).border(1.dp, if (blocked) BubuColor.BurgundySoft else NbEdge, shape).pressScale(a.onBalance).padding(horizontal = 18.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Box(Modifier.size(46.dp).clip(RoundedCornerShape(15.dp)).background(Color(0xFFEEF1F6)), contentAlignment = Alignment.Center) { BubuIcon("account_balance_wallet", size = 24.dp, tint = BubuColor.Blue) }
        Column(Modifier.weight(1f)) {
            Text(stringResource(R.string.gd_commission), style = BubuType.section.copy(color = BubuColor.Navy, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold), maxLines = 2)
            Text(amount, style = BubuType.bodySm.copy(color = NbMuted, fontSize = 13.sp), maxLines = 1)
        }
        Box(
            Modifier.heightIn(min = DriverTouchMin).clip(RoundedCornerShape(24.dp)).background(BubuColor.Navy).pressScale(a.onPayCommission).semantics { role = Role.Button }.padding(horizontal = 18.dp),
            contentAlignment = Alignment.Center
        ) { Text(stringResource(R.string.gd_pay_now), style = BubuType.label.copy(color = Color.White, fontWeight = FontWeight.Bold), maxLines = 1) }
    }
}

@Composable
private fun Notices(s: DriverDashboardState, a: DriverDashboardActions, blocked: Boolean) {
    val any = s.commissionActionRequired || s.scheduledEntry || s.activeJob != 0 || s.offline || blocked || s.approval != DriverApprovalStatus.APPROVED || s.onlineRefused || s.online || s.showMesh
    if (!any) return
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (s.showMesh) dz.kherja.app.ui.screens.passenger.glass.OfflineCard(dz.kherja.app.ui.screens.passenger.glass.OfflineEntry.MESH, a.onMesh)
        if (s.scheduledEntry) DarkNotice(stringResource(R.string.sd_home_banner), BubuColor.BlueSoft, "event", stringResource(R.string.dv_view), a.onScheduled)
        if (s.activeJob != 0) DarkNotice(stringResource(R.string.gd_active_job_banner), BubuColor.BlueSoft, "directions_car", stringResource(R.string.gd_resume), a.onResume)
        // Marked online but the phone has no connection: say plainly that no requests can arrive (never keep showing "You are online").
        if (s.offline && s.online) DarkNotice(stringResource(R.string.dv_connection_lost), DangerOnDark, "wifi_off")
        else if (s.offline) DarkNotice(stringResource(R.string.gd_offline_banner), WarnOnDark, "wifi_off")
        if (s.commissionActionRequired) DarkNotice(stringResource(R.string.cp_home_needs_info), BubuColor.BurgundySoft, "error", stringResource(R.string.cp_answer), a.onCommissionAction)
        if (blocked) DarkNotice(
            stringResource(R.string.gd_blocked_banner, money(s.commissionBlockedDzd ?: 0.0)), DangerOnDark, "warning",
            stringResource(R.string.gd_pay_now), a.onPayCommission
        )
        when (s.approval) {
            DriverApprovalStatus.PENDING_DOCUMENTS -> DarkNotice(stringResource(R.string.gd_banner_pending_docs), WarnOnDark, "description", stringResource(R.string.gd_open), a.onDocuments)
            DriverApprovalStatus.UNDER_REVIEW -> DarkNotice(stringResource(R.string.gd_banner_under_review), BubuColor.BlueSoft, "hourglass_top", stringResource(R.string.gd_open), a.onDocuments)
            DriverApprovalStatus.REJECTED -> DarkNotice(
                if (s.rejectionReason.isNullOrBlank()) stringResource(R.string.gd_banner_rejected_plain) else stringResource(R.string.gd_banner_rejected, s.rejectionReason),
                DangerOnDark, "error", stringResource(R.string.gd_open), a.onDocuments
            )
            DriverApprovalStatus.SUSPENDED -> DarkNotice(stringResource(R.string.gd_banner_suspended), DangerOnDark, "warning")
            DriverApprovalStatus.APPROVED -> Unit
        }
        if (s.onlineRefused && !blocked && s.approval == DriverApprovalStatus.APPROVED) DarkNotice(stringResource(if (s.offline) R.string.dv_go_online_failed_network else R.string.gd_online_failed), DangerOnDark, "error")
        // A driver sitting on Home must SEE that a request arrived (the list is polled while online), not discover it by opening the list.
        if (s.offline) Unit
        else if (s.online && !blocked && (s.nearbyRequests ?: 0) > 0) DarkNotice(stringResource(R.string.dv_requests_waiting, s.nearbyRequests ?: 0), BubuColor.BlueSoft, "notifications", stringResource(R.string.dv_view), a.onRequests)
        else if (s.online && !blocked) DarkNotice(stringResource(R.string.gd_online_note), NbGreen, "radio_button_checked")
    }
}

private val DangerOnDark = Color(0xFFC0262D)
private val WarnOnDark = Color(0xFFB45309)

/** Dark panel notice: tinted glyph tile, white text, optional blue action pill (>= 48 dp). */
@Composable
private fun DarkNotice(text: String, tone: Color, icon: String, actionText: String? = null, onAction: (() -> Unit)? = null) {
    val shape = RoundedCornerShape(22.dp)
    Row(
        Modifier.fillMaxWidth().clip(shape).background(NbPanel).border(1.dp, tone.copy(alpha = 0.55f), shape).padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(Modifier.size(36.dp).clip(RoundedCornerShape(12.dp)).background(tone.copy(alpha = 0.16f)), contentAlignment = Alignment.Center) { BubuIcon(icon, size = 20.dp, tint = tone) }
        Text(text, style = BubuType.body.copy(color = BubuColor.Navy), modifier = Modifier.weight(1f), maxLines = 4)
        if (actionText != null && onAction != null) Box(
            Modifier.heightIn(min = DriverTouchMin).clip(RoundedCornerShape(24.dp)).background(BubuColor.Navy).pressScale(onAction).semantics { role = Role.Button }.padding(horizontal = 16.dp),
            contentAlignment = Alignment.Center
        ) { Text(actionText, style = BubuType.label.copy(color = Color.White, fontWeight = FontWeight.Bold), maxLines = 1) }
    }
}

@Composable
private fun ShortcutTile(title: String, icon: String, onClick: () -> Unit, modifier: Modifier, sub: String, subColor: Color) {
    val shape = RoundedCornerShape(26.dp)
    Column(
        modifier.heightIn(min = 112.dp).clip(shape).background(NbPanel).border(1.dp, NbEdge, shape).pressScale(onClick).padding(16.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        BubuIcon(icon, size = 26.dp, tint = BubuColor.Blue)
        Spacer(Modifier.height(12.dp))
        Column {
            Text(title, style = BubuType.section.copy(color = BubuColor.Navy, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold), maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(sub, style = BubuType.bodySm.copy(color = subColor), maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}
