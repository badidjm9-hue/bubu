package dz.kherja.app.ui.screens.driver.glass

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dz.kherja.app.R
import dz.kherja.app.data.model.DriverApprovalStatus
import dz.kherja.app.ui.glass.*

// ============================================================================ D18 / D19 / D20 — driver home
data class DriverDashboardState(
    val earningsToday: Double? = null,
    val online: Boolean = false,
    val busy: Boolean = false,
    val approval: DriverApprovalStatus = DriverApprovalStatus.APPROVED,
    val rejectionReason: String? = null,
    /** Overdue commission in DZD when the driver is blocked; null = not blocked. */
    val commissionOverdueDzd: Double? = null,
    val offline: Boolean = false,
    val loadingEarnings: Boolean = false,
    val onlineApprovalError: Boolean = false,
    val unread: Int = 0,
    val openRequests: Int = 0,
)

data class DriverDashboardActions(
    val onToggleOnline: () -> Unit = {}, val onBell: () -> Unit = {}, val onRequests: () -> Unit = {}, val onDeliveries: () -> Unit = {},
    val onBalance: () -> Unit = {}, val onProfile: () -> Unit = {}, val onPayCommission: () -> Unit = {}, val onDocuments: () -> Unit = {},
    val onMap: () -> Unit = {}, val onEarnings: () -> Unit = {},
)

@Composable
fun DriverDashboardContent(state: DriverDashboardState, actions: DriverDashboardActions, bottomInset: Dp = 104.dp) {
    val blocked = state.commissionOverdueDzd != null
    val canGoOnline = state.approval == DriverApprovalStatus.APPROVED && !blocked
    BubuBackground {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = bottomInset), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            item {
                BubuNavyHeader {
                    BubuDriverTopRow(stringResource(R.string.gd_driver_word), stringResource(R.string.gd_notifications), state.unread, actions.onBell)
                    val label = stringResource(R.string.gd_today_earnings)
                    Box(Modifier.pressScale(actions.onEarnings)) {
                        BubuEarningsCard(
                            label, if (state.earningsToday == null) (if (state.loadingEarnings) "…" else stringResource(R.string.gd_dash)) else money(state.earningsToday), icon = "analytics"
                        )
                    }
                    BubuGoOnlineButton(
                        stringResource(if (state.online) R.string.gd_go_offline else R.string.gd_go_online), goingOnline = !state.online,
                        onClick = actions.onToggleOnline, loading = state.busy,
                        enabled = state.online || canGoOnline || blocked || state.approval != DriverApprovalStatus.APPROVED
                    )
                    if (state.online) Text(stringResource(R.string.gd_online_note), style = BubuType.bodySm.copy(color = androidx.compose.ui.graphics.Color.White.copy(alpha = 0.85f)))
                    else Text(stringResource(R.string.gd_offline_note), style = BubuType.bodySm.copy(color = androidx.compose.ui.graphics.Color.White.copy(alpha = 0.85f)))
                }
            }
            item {
                Column(Modifier.padding(horizontal = BubuSpace.Screen), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    DriverOfflineStrip(state.offline)
                    if (blocked) BubuNoticeBanner(
                        stringResource(R.string.gd_blocked_banner, money(state.commissionOverdueDzd ?: 0.0)), BubuStatus.Danger, icon = "payment_due",
                        actionText = stringResource(R.string.gd_pay_now), onAction = actions.onPayCommission
                    )
                    when (state.approval) {
                        DriverApprovalStatus.PENDING_DOCUMENTS -> BubuNoticeBanner(stringResource(R.string.gd_banner_pending_docs), BubuStatus.Warning, icon = "documents", actionText = stringResource(R.string.gd_open), onAction = actions.onDocuments)
                        DriverApprovalStatus.UNDER_REVIEW -> BubuNoticeBanner(stringResource(R.string.gd_banner_under_review), BubuStatus.Info, icon = "pending_review")
                        DriverApprovalStatus.REJECTED -> BubuNoticeBanner(stringResource(R.string.gd_banner_rejected, state.rejectionReason ?: ""), BubuStatus.Danger, icon = "rejected_doc", actionText = stringResource(R.string.gd_open), onAction = actions.onDocuments)
                        DriverApprovalStatus.SUSPENDED -> BubuNoticeBanner(stringResource(R.string.gd_banner_suspended), BubuStatus.Danger, icon = "warning")
                        DriverApprovalStatus.APPROVED -> Unit
                    }
                    if (state.onlineApprovalError && state.approval == DriverApprovalStatus.APPROVED) BubuInlineError(stringResource(R.string.gd_online_failed))
                }
            }
            item {
                Column(Modifier.padding(horizontal = BubuSpace.Screen), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        BubuQuickTile(stringResource(R.string.gd_tile_requests), "ride_requests", actions.onRequests, Modifier.weight(1f), badge = state.openRequests)
                        BubuQuickTile(stringResource(R.string.gd_tile_deliveries), "deliveries", actions.onDeliveries, Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        BubuQuickTile(stringResource(R.string.gd_tile_balance), "balance", actions.onBalance, Modifier.weight(1f))
                        BubuQuickTile(stringResource(R.string.gd_tile_profile), "profile", actions.onProfile, Modifier.weight(1f))
                    }
                }
            }
            item { BubuDriverBanner(stringResource(R.string.gd_banner_l1), stringResource(R.string.gd_banner_l2), Modifier.padding(horizontal = BubuSpace.Screen), onClick = actions.onMap) }
        }
    }
}

// ============================================================================ D21 — driver map
data class DriverMapState(val online: Boolean = false, val openRequests: Int = 0, val busy: Boolean = false, val blockedDzd: Double? = null, val offline: Boolean = false)
data class DriverMapActions(val onBack: () -> Unit = {}, val onToggleOnline: () -> Unit = {}, val onRequests: () -> Unit = {}, val onPay: () -> Unit = {})

@Composable
fun DriverMapContent(state: DriverMapState, actions: DriverMapActions, liveMap: (@Composable (Modifier) -> Unit)? = null) {
    BubuMapSheetLayout(
        onBack = actions.onBack, backDescription = stringResource(R.string.gd_back),
        map = { m -> BubuMapView(m, showRoute = false, previewChip = stringResource(R.string.gd_map_preview), liveMap = liveMap) },
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(if (state.online) R.string.gd_map_online_title else R.string.gd_map_offline_title), style = BubuType.heading)
                Text(stringResource(if (state.online) R.string.gd_map_online_sub else R.string.gd_map_offline_sub), style = BubuType.bodySm)
            }
            StatusBadge(stringResource(if (state.online) R.string.gd_status_online else R.string.gd_status_offline), if (state.online) BubuStatus.Success else BubuStatus.Neutral)
        }
        DriverOfflineStrip(state.offline)
        if (state.blockedDzd != null) BubuNoticeBanner(stringResource(R.string.gd_blocked_banner, money(state.blockedDzd)), BubuStatus.Danger, icon = "payment_due", actionText = stringResource(R.string.gd_pay_now), onAction = actions.onPay)
        BubuGoOnlineButton(stringResource(if (state.online) R.string.gd_go_offline else R.string.gd_go_online), !state.online, actions.onToggleOnline, loading = state.busy)
        if (state.online) BubuButton(stringResource(R.string.gd_view_requests, state.openRequests), actions.onRequests, leadingIcon = "ride_requests")
    }
}
