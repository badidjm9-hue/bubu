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

private val HeaderBrush: Brush get() = Brush.linearGradient(listOf(BubuColor.NavyDeep, BubuColor.Navy, BubuColor.NavyMid))

@Composable
fun DriverDashboardContent(state: DriverDashboardState, actions: DriverDashboardActions, bottomInset: Dp = 112.dp) {
    val blocked = state.commissionBlockedDzd != null
    val approved = state.approval == DriverApprovalStatus.APPROVED
    BubuBackground {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = bottomInset), verticalArrangement = Arrangement.spacedBy(0.dp)) {
            item { BubuEnterItem(0) { DashboardHeader(state, actions, blocked, approved) } }
            item {
                BubuEnterItem(1) { Column(Modifier.padding(horizontal = 16.dp).padding(top = 24.dp), verticalArrangement = Arrangement.spacedBy(24.dp)) {
                    Notices(state, actions, blocked)
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            ShortcutTile(
                                stringResource(R.string.gd_tile_requests), "directions_car", BubuColor.LightBlue, BubuColor.OnLightBlue, actions.onRequests, Modifier.weight(1f),
                                sub = when {
                                    !state.online -> stringResource(R.string.gd_tile_requests_offline)
                                    state.nearbyRequests == null -> stringResource(R.string.gd_dash)
                                    state.nearbyRequests == 0 -> stringResource(R.string.gd_tile_requests_none)
                                    else -> stringResource(R.string.gd_tile_requests_nearby, state.nearbyRequests)
                                },
                                subColor = if (state.online && (state.nearbyRequests ?: 0) > 0) BubuColor.Blue else BubuColor.TextSecondary
                            )
                            ShortcutTile(
                                stringResource(R.string.gd_tile_deliveries), "two_wheeler", BubuColor.LightBurgundy, BubuColor.Burgundy, actions.onDeliveries, Modifier.weight(1f),
                                sub = stringResource(R.string.gd_tile_deliveries_sub), subColor = BubuColor.TextSecondary
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            ShortcutTile(
                                stringResource(R.string.gd_tile_balance), "account_balance_wallet", BubuColor.SurfaceContainer, BubuColor.Navy, actions.onBalance, Modifier.weight(1f),
                                sub = stringResource(R.string.gd_tile_balance_sub), subColor = BubuColor.TextSecondary
                            )
                            ShortcutTile(
                                stringResource(R.string.gd_tile_profile), "badge", BubuColor.SurfaceContainer, BubuColor.Navy, actions.onProfile, Modifier.weight(1f),
                                sub = stringResource(if (state.docsVerified) R.string.gd_tile_docs_ok else R.string.gd_tile_docs_todo),
                                subColor = if (state.docsVerified) BubuColor.Success else BubuColor.Warning
                            )
                        }
                    }
                    ZoneCard(state, actions.onRequests)
                } }
            }
        }
    }
}

@Composable
private fun DashboardHeader(s: DriverDashboardState, a: DriverDashboardActions, blocked: Boolean, approved: Boolean) {
    val shape = RoundedCornerShape(bottomStart = BubuRadius.Card, bottomEnd = BubuRadius.Card)
    Column(
        Modifier.fillMaxWidth().bubuShadow(y = 18.dp, blur = 40.dp, shape = shape, color = BubuColor.Blue, alpha = 0.35f)
            .clip(shape).background(HeaderBrush).statusBarsPadding().padding(horizontal = 16.dp).padding(top = 24.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        val bellDesc = stringResource(R.string.gd_notifications)
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(Modifier.size(44.dp).clip(CircleShape).background(BubuColor.Card.copy(alpha = 0.18f)).border(2.dp, Color.White.copy(alpha = 0.8f), CircleShape), contentAlignment = Alignment.Center) {
                    Text(initialsOf(s.name), style = BubuType.label.copy(color = Color.White))
                }
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(stringResource(R.string.gd_title_driver), style = BubuType.section.copy(color = Color.White))
                        if (s.verified) BubuIcon("verified", size = 16.dp, tint = Color.White, filled = true)
                    }
                    val line = listOfNotNull(s.name.takeIf { it.isNotBlank() }, s.rating?.takeIf { it > 0.0 }?.let { "%.1f ★".format(java.util.Locale.US, it) }).joinToString(" • ")
                    if (line.isNotEmpty()) Text(line, style = BubuType.bodySm.copy(color = Color.White), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            Box(Modifier.size(DriverTouchMin).clip(CircleShape).background(BubuColor.Card.copy(alpha = 0.15f)).border(1.dp, BubuColor.Hairline.copy(alpha = 0.25f), CircleShape).pressScale(a.onBell).semantics { contentDescription = bellDesc; role = Role.Button }, contentAlignment = Alignment.Center) {
                BubuIcon("notifications", size = 20.dp, tint = Color.White)
                if (s.unread > 0) Box(Modifier.align(Alignment.TopEnd).padding(top = 8.dp, end = 8.dp).size(8.dp).clip(CircleShape).background(BubuColor.Burgundy).border(2.dp, Color.White, CircleShape))
            }
        }
        EarningsGlass(s, a)
        GoPill(s, a, blocked, approved)
    }
}

@Composable
private fun EarningsGlass(s: DriverDashboardState, a: DriverDashboardActions) {
    val shape = RoundedCornerShape(BubuRadius.Card)
    Column(Modifier.fillMaxWidth().clip(shape).background(BubuColor.Navy.copy(alpha = 0.35f)).border(1.dp, BubuColor.Hairline.copy(alpha = 0.25f), shape).pressScale(a.onEarnings).padding(20.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.gd_today_earnings), style = BubuType.bodySm.copy(color = Color.White.copy(alpha = 0.9f)))
                Box(Modifier.bubuDeblur(s.loadingStats && s.todayDzd == null)) {
                    if (s.loadingStats && s.todayDzd == null) SkeletonBox(Modifier.padding(top = 6.dp).size(width = 150.dp, height = 36.dp), 36.dp)
                    else Text(s.todayDzd?.let { money(it) } ?: stringResource(R.string.gd_dash), style = BubuType.display.copy(color = Color.White), modifier = Modifier.padding(top = 2.dp), maxLines = 1)
                }
            }
            Box(Modifier.size(40.dp).clip(RoundedCornerShape(BubuRadius.Md)).background(BubuColor.Card.copy(alpha = 0.20f)), contentAlignment = Alignment.Center) {
                BubuIcon("bar_chart", size = 22.dp, tint = Color.White)
            }
        }
        Box(Modifier.padding(top = 16.dp).fillMaxWidth().height(1.dp).background(BubuColor.Card.copy(alpha = 0.20f)))
        if (s.statsError) Row(Modifier.padding(top = 12.dp).pressScale(a.onRetryStats), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            BubuIcon("refresh", size = 16.dp, tint = Color.White)
            Text(stringResource(R.string.gd_stats_error), style = BubuType.bodySm.copy(color = Color.White))
        } else Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Stat(stringResource(R.string.gd_weekly), s.weekDzd?.let { money(it) }, Modifier.weight(1f))
            Stat(stringResource(R.string.gd_rides), s.ridesToday?.toString(), Modifier.weight(1f))
            Stat(stringResource(R.string.gd_commission), s.commissionWeekDzd?.let { money(it) }, Modifier.weight(1f))
        }
    }
}

@Composable
private fun Stat(label: String, value: String?, modifier: Modifier) {
    Column(modifier) {
        Text(label, style = BubuType.bodySm.copy(color = Color.White.copy(alpha = 0.9f)), maxLines = 1)
        Text(value ?: stringResource(R.string.gd_dash), style = BubuType.label.copy(color = Color.White), maxLines = 1)
    }
}

/** White pill: green dot + "Go Online" (Stitch status-toggle). Blocked / unapproved drivers get a pill that leads somewhere useful. */
@Composable
private fun GoPill(s: DriverDashboardState, a: DriverDashboardActions, blocked: Boolean, approved: Boolean) {
    val shape = RoundedCornerShape(BubuRadius.Pill)
    val (label, dot, click) = when {
        s.online -> Triple(stringResource(R.string.gd_go_offline), BubuColor.Burgundy, a.onToggleOnline)
        blocked -> Triple(stringResource(R.string.gd_settle_to_go_online), BubuColor.Burgundy, a.onPayCommission)
        !approved -> Triple(stringResource(R.string.gd_finish_verification), BubuColor.Warning, a.onDocuments)
        else -> Triple(stringResource(R.string.gd_go_online), BubuColor.Success, a.onToggleOnline)
    }
    Row(
        Modifier.fillMaxWidth().bubuShadow(y = 12.dp, blur = 28.dp, shape = shape, color = BubuColor.ShadowNavy, alpha = 0.28f)
            .clip(shape).background(BubuColor.Card).alpha(if (s.busy) 0.8f else 1f).pressScale({ if (!s.busy) click() }).semantics { role = Role.Button; contentDescription = label }.heightIn(min = DriverPrimaryHeight).padding(horizontal = 24.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally)
    ) {
        if (s.busy) BubuSpinner(size = 16.dp) else Box(Modifier.size(12.dp).clip(CircleShape).background(dot))
        Text(label, style = BubuType.section.copy(color = BubuColor.Navy), maxLines = 2, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
    }
}

@Composable
private fun Notices(s: DriverDashboardState, a: DriverDashboardActions, blocked: Boolean) {
    val any = s.commissionActionRequired || s.scheduledEntry || s.activeJob != 0 || s.offline || blocked || s.approval != DriverApprovalStatus.APPROVED || s.onlineRefused || s.online || s.showMesh
    if (!any) return
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (s.showMesh) dz.kherja.app.ui.screens.passenger.glass.OfflineCard(dz.kherja.app.ui.screens.passenger.glass.OfflineEntry.MESH, a.onMesh)
        if (s.scheduledEntry) BubuNoticeBanner(stringResource(R.string.sd_home_banner), BubuStatus.Info, icon = "event", actionText = stringResource(R.string.dv_view), onAction = a.onScheduled)
        if (s.activeJob != 0) BubuNoticeBanner(stringResource(R.string.gd_active_job_banner), BubuStatus.Info, icon = "directions_car", actionText = stringResource(R.string.gd_resume), onAction = a.onResume)
        // Marked online but the phone has no connection: say plainly that no requests can arrive (never keep showing "You are online").
        if (s.offline && s.online) BubuNoticeBanner(stringResource(R.string.dv_connection_lost), BubuStatus.Danger, icon = "wifi_off") else DriverOfflineStrip(s.offline)
        if (s.commissionActionRequired) BubuNoticeBanner(stringResource(R.string.cp_home_needs_info), BubuStatus.Burgundy, icon = "error", actionText = stringResource(R.string.cp_answer), onAction = a.onCommissionAction)
        if (blocked) BubuNoticeBanner(
            stringResource(R.string.gd_blocked_banner, money(s.commissionBlockedDzd ?: 0.0)), BubuStatus.Danger, icon = "warning",
            actionText = stringResource(R.string.gd_pay_now), onAction = a.onPayCommission
        )
        when (s.approval) {
            DriverApprovalStatus.PENDING_DOCUMENTS -> BubuNoticeBanner(stringResource(R.string.gd_banner_pending_docs), BubuStatus.Warning, icon = "description", actionText = stringResource(R.string.gd_open), onAction = a.onDocuments)
            DriverApprovalStatus.UNDER_REVIEW -> BubuNoticeBanner(stringResource(R.string.gd_banner_under_review), BubuStatus.Info, icon = "hourglass_top", actionText = stringResource(R.string.gd_open), onAction = a.onDocuments)
            DriverApprovalStatus.REJECTED -> BubuNoticeBanner(
                if (s.rejectionReason.isNullOrBlank()) stringResource(R.string.gd_banner_rejected_plain) else stringResource(R.string.gd_banner_rejected, s.rejectionReason),
                BubuStatus.Danger, icon = "error", actionText = stringResource(R.string.gd_open), onAction = a.onDocuments
            )
            DriverApprovalStatus.SUSPENDED -> BubuNoticeBanner(stringResource(R.string.gd_banner_suspended), BubuStatus.Danger, icon = "warning")
            DriverApprovalStatus.APPROVED -> Unit
        }
        if (s.onlineRefused && !blocked && s.approval == DriverApprovalStatus.APPROVED) BubuInlineError(stringResource(if (s.offline) R.string.dv_go_online_failed_network else R.string.gd_online_failed))
        // A driver sitting on Home must SEE that a request arrived (the list is polled while online), not discover it by opening the list.
        if (s.offline) Unit
        else if (s.online && !blocked && (s.nearbyRequests ?: 0) > 0) BubuNoticeBanner(stringResource(R.string.dv_requests_waiting, s.nearbyRequests ?: 0), BubuStatus.Info, icon = "notifications", actionText = stringResource(R.string.dv_view), onAction = a.onRequests)
        else if (s.online && !blocked) BubuNoticeBanner(stringResource(R.string.gd_online_note), BubuStatus.Success, icon = "radio_button_checked")
    }
}

@Composable
private fun ShortcutTile(
    title: String, icon: String, iconBg: Color, iconFg: Color, onClick: () -> Unit, modifier: Modifier, sub: String, subColor: Color,
) {
    val shape = RoundedCornerShape(BubuRadius.Card)
    Row(
        modifier.bubuShadow(y = 10.dp, blur = 28.dp, shape = shape, color = BubuColor.Blue, alpha = 0.10f)
            .clip(shape).background(BubuColor.Card.copy(alpha = 0.90f)).border(1.dp, BubuColor.Hairline, shape).pressScale(onClick).padding(14.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        val id3d = dz.kherja.app.ui.glass.Bubu3D.id(icon)
        if (id3d != null) dz.kherja.app.ui.glass.Bubu3DImage(id3d, 44.dp) else
        Box(Modifier.size(40.dp).clip(RoundedCornerShape(BubuRadius.Md)).background(iconBg), contentAlignment = Alignment.Center) { BubuIcon(icon, size = 20.dp, tint = iconFg) }
        Column(Modifier.weight(1f)) {
            Text(title, style = BubuType.labelMd, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(sub, style = BubuType.bodySm.copy(color = subColor), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/**
 * "Your zone" status card. There is no live demand data behind it, so it says only what is true: the driver's city and whether they
 * are receiving requests. (It used to be a drawn pseudo-map that looked like live data; removed.)
 */
@Composable
private fun ZoneCard(s: DriverDashboardState, onRequests: () -> Unit) {
    val shape = RoundedCornerShape(BubuRadius.Card)
    Row(
        Modifier.fillMaxWidth().bubuShadow(y = 10.dp, blur = 28.dp, shape = shape, color = BubuColor.Blue, alpha = 0.10f).clip(shape).background(BubuColor.Card.copy(alpha = 0.90f)).border(1.dp, BubuColor.Hairline, shape)
            .pressScale(onRequests).padding(16.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Box(Modifier.size(48.dp).clip(CircleShape).background(if (s.online) BubuColor.SuccessSoft else BubuColor.SurfaceContainer), contentAlignment = Alignment.Center) {
            BubuIcon("location_on", size = 24.dp, tint = if (s.online) BubuColor.OnSuccessSoft else BubuColor.Navy, filled = true)
        }
        Column(Modifier.weight(1f)) {
            Text(s.zone?.takeIf { it.isNotBlank() } ?: stringResource(R.string.gd_zone_default), style = BubuType.label, maxLines = 1)
            Text(stringResource(if (s.online) R.string.gd_zone_online else R.string.gd_zone_offline), style = BubuType.body.copy(color = BubuColor.TextSecondary), maxLines = 3)
        }
    }
}
