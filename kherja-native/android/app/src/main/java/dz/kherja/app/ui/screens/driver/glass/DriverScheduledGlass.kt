package dz.kherja.app.ui.screens.driver.glass

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dz.kherja.app.R
import dz.kherja.app.data.model.*
import dz.kherja.app.ui.glass.*
import dz.kherja.app.ui.glass.motion.BubuEnterItem

// BUBU NIGHT DISPATCH: "Tomorrow's rides" proposals + "My accepted rides". Stateless; every outcome shown comes from the server (see SchedReducer).

data class SchedActions(
    val onBack: () -> Unit = {}, val onTab: (Int) -> Unit = {}, val onRetry: () -> Unit = {}, val onToggle: (String) -> Unit = {},
    val onAccept: (String) -> Unit = {}, val onDecline: (String) -> Unit = {}, val onBundle: () -> Unit = {},
    val onReady: (String) -> Unit = {}, val onAskCancel: (String) -> Unit = {}, val onConfirmCancel: () -> Unit = {}, val onKeep: () -> Unit = {},
)

/** Programme summary figures (all server values; the fare sum is an estimate and is labelled so). */
data class SchedSummary(val count: Int, val first: String, val last: String, val km: Double, val fare: Double)
fun programmeSummary(rides: List<SchedRideView>): SchedSummary? {
    if (rides.isEmpty()) return null
    val s = rides.sortedBy { it.scheduledAt }
    return SchedSummary(s.size, s.first().time, s.last().time, s.sumOf { it.distanceKm ?: 0.0 }, s.sumOf { it.fareEstimateDzd ?: 0.0 })
}

@Composable
private fun failureText(f: DispatchFailure) = stringResource(when (f) {
    DispatchFailure.TAKEN -> R.string.sd_f_taken; DispatchFailure.CONFLICT -> R.string.sd_f_conflict; DispatchFailure.UNAVAILABLE -> R.string.sd_f_unavailable
    DispatchFailure.COMMISSION -> R.string.sd_f_commission; DispatchFailure.OFFLINE -> R.string.sd_f_offline; DispatchFailure.NETWORK -> R.string.sd_f_network; DispatchFailure.GENERIC -> R.string.sd_f_generic
})
@Composable
private fun reasonText(r: RejectReason) = stringResource(when (r) {
    RejectReason.TAKEN -> R.string.sd_r_taken; RejectReason.EXPIRED -> R.string.sd_r_expired; RejectReason.TIME_CONFLICT -> R.string.sd_r_conflict; RejectReason.COMMISSION -> R.string.sd_r_commission; RejectReason.OTHER -> R.string.sd_r_other
})

@Composable
private fun NoticeBlock(n: SchedNotice) {
    val text = when (n.kind) {
        NoticeKind.ACCEPTED -> stringResource(R.string.sd_ok_accepted); NoticeKind.BUNDLE_ACCEPTED -> stringResource(R.string.sd_ok_bundle, n.count)
        NoticeKind.READY -> stringResource(R.string.sd_ok_ready); NoticeKind.CANCELLED -> stringResource(R.string.sd_ok_cancelled); NoticeKind.DECLINED -> stringResource(R.string.sd_ok_declined)
        NoticeKind.FAILED -> failureText(n.failure ?: DispatchFailure.GENERIC)
    }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        BubuNoticeBanner(text, if (n.success) BubuStatus.Success else BubuStatus.Danger, icon = if (n.success) "check_circle" else "error")
        n.lines.forEach { l -> Text("${l.time}  ${l.route}: ${reasonText(l.reason)}", style = BubuType.bodySm.copy(color = BubuColor.TextSecondary)) }
    }
}

@Composable
fun SchedulerContent(s: SchedState, a: SchedActions, offline: Boolean = false) {
    val tabs = listOf(stringResource(R.string.sd_tab_proposals), stringResource(R.string.sd_tab_mine))
    val sheet = s.confirmCancel != null
    NBDriverPage(stringResource(R.string.sd_title), onBack = a.onBack, backDescription = stringResource(R.string.gd_back), notice = { DriverOfflineStrip(offline) },
        header = { Text(stringResource(R.string.sd_eyebrow), style = BubuType.body.copy(color = NBPalette.Muted)); NBDarkTabs(tabs, s.tab, a.onTab) },
        footer = if (s.tab == 0 && s.selected.size >= 2) ({ BubuHint(stringResource(R.string.sd_bundle_hint)); NBButton(stringResource(R.string.sd_bundle_accept, s.selected.size), a.onBundle, loading = s.bundleBusy, enabled = !offline) }) else null) {
        s.notice?.let { NoticeBlock(it) }
        val loading = s.loading && s.proposals == null && s.rides == null
        Box(Modifier.bubuDeblur(loading)) {
            when {
                loading -> Column(verticalArrangement = Arrangement.spacedBy(12.dp)) { SkeletonCard(lines = 3); SkeletonCard(lines = 3) }
                s.loadError != null && (if (s.tab == 0) s.proposals else s.rides) == null -> ErrorState(stringResource(R.string.sd_load_error), body = failureText(s.loadError), retryText = stringResource(R.string.gd_retry), onRetry = a.onRetry)
                s.tab == 0 -> ProposalList(s, a, offline)
                else -> MineList(s, a, offline)
            }
        }
    }
    BubuSheetSlideUp(sheet) { CancelSheet(s.confirmCancel?.let { it in s.busy } == true, a) }
}

@Composable private fun BubuHint(t: String) = Text(t, style = BubuType.bodySm.copy(color = BubuColor.TextSecondary), modifier = Modifier.fillMaxWidth())

@Composable
private fun ProposalList(s: SchedState, a: SchedActions, offline: Boolean) {
    val list = s.proposals.orEmpty()
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (list.isEmpty()) EmptyState(stringResource(R.string.sd_empty_title), body = stringResource(R.string.sd_empty_body))
        else {
            BubuHint(stringResource(R.string.sd_intro))
            if (s.selected.size < 2 && list.size > 1) BubuHint(stringResource(R.string.sd_bundle_pick))
            list.forEachIndexed { i, p -> BubuEnterItem(i) { ProposalCard(p, s, a, offline) } }
        }
    }
}

@Composable
private fun RideFacts(r: SchedRideView) {
    val lang = bubuLang()
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        DriverChip(stringResource(if (r.vehicleType == "motorcycle") R.string.sd_vehicle_moto else R.string.sd_vehicle_car))
        r.distanceKm?.let { DriverChip(BubuFormat.distanceKm(it, lang)) }
    }
    if (r.preferFemaleDriver) WomenBadge()
}

@Composable
private fun FareBlock(r: SchedRideView) {
    val fare = r.fareEstimateDzd ?: return
    FareHero(stringResource(R.string.sd_fare_label), money(fare))
    Text(stringResource(R.string.sd_fare_note), style = BubuType.bodySm.copy(color = BubuColor.TextSecondary), modifier = Modifier.fillMaxWidth())
}

@Composable
private fun ProposalCard(p: SchedProposal, s: SchedState, a: SchedActions, offline: Boolean) {
    val r = p.ride; val busy = p.id in s.busy
    val picked = p.id in s.selected; val canPick = SchedReducer.canSelect(s, p.id)
    val clash = !picked && !canPick
    WhiteCard(Modifier.then(if (picked) Modifier.border(2.dp, BubuColor.Blue, RoundedCornerShape(BubuRadius.Card)) else Modifier)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(r.time, style = BubuType.title, modifier = Modifier.weight(1f))
            when (p.kind) { "direct" -> DriverChip(stringResource(R.string.sd_kind_direct)); "replacement" -> DriverChip(stringResource(R.string.sd_kind_replacement)); else -> Unit }
        }
        Spacer(Modifier.height(10.dp))
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            RoutePairCard(r.pickup.addressText, r.dropoff.addressText)
            RideFacts(r)
            FareBlock(r)
            if (clash) Text(stringResource(R.string.sd_overlap), style = BubuType.bodySm.copy(color = BubuColor.Warning))
            NBButton(stringResource(R.string.sd_accept), { a.onAccept(p.id) }, loading = busy && !s.bundleBusy, enabled = !offline && !(busy && s.bundleBusy))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                NBButton(stringResource(if (picked) R.string.sd_selected else R.string.sd_select), { a.onToggle(p.id) }, Modifier.weight(1f), style = if (picked) BubuButtonStyle.Primary else BubuButtonStyle.Glass, compact = true, enabled = canPick && !busy, leadingIcon = if (picked) "check_circle" else null)
                NBButton(stringResource(R.string.gd_decline), { a.onDecline(p.id) }, Modifier.weight(1f), style = BubuButtonStyle.Destructive, compact = true, enabled = !busy && !offline)
            }
        }
    }
}

@Composable
private fun MineList(s: SchedState, a: SchedActions, offline: Boolean) {
    val list = s.rides.orEmpty(); val lang = bubuLang()
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        programmeSummary(list)?.let { m ->
            WhiteCard {
                Text(stringResource(R.string.sd_summary_title), style = BubuType.heading)
                Spacer(Modifier.height(6.dp))
                Text(stringResource(R.string.sd_summary_rides, m.count), style = BubuType.label)
                Text(stringResource(R.string.sd_summary_span, m.first, m.last), style = BubuType.body)
                if (m.km > 0) Text(stringResource(R.string.sd_summary_dist, BubuFormat.distanceKm(m.km, lang)), style = BubuType.body)
                if (m.fare > 0) Text(stringResource(R.string.sd_summary_fare, money(m.fare)), style = BubuType.bodySm.copy(color = BubuColor.TextSecondary))
            }
        }
        if (list.isEmpty()) EmptyState(stringResource(R.string.sd_mine_empty_title), body = stringResource(R.string.sd_mine_empty_body))
        else list.forEachIndexed { i, r -> BubuEnterItem(i) { MineCard(r, r.id in s.busy, a, offline) } }
    }
}

@Composable
private fun MineCard(r: SchedRideView, busy: Boolean, a: SchedActions, offline: Boolean) {
    WhiteCard {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(r.time, style = BubuType.title, modifier = Modifier.weight(1f))
            if (r.ready) StatusBadge(stringResource(R.string.sd_ready_chip), BubuStatus.Success)
            else StatusBadge(stringResource(if (r.status == "active") R.string.sd_status_active else R.string.sd_status_assigned), BubuStatus.Info)
        }
        Text(r.date, style = BubuType.bodySm.copy(color = BubuColor.TextSecondary))
        Spacer(Modifier.height(10.dp))
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            RoutePairCard(r.pickup.addressText, r.dropoff.addressText)
            RideFacts(r)
            FareBlock(r)
            if (!r.ready) {
                Text(stringResource(R.string.sd_ready_ask), style = BubuType.bodySm.copy(color = BubuColor.TextSecondary))
                NBButton(stringResource(R.string.sd_ready_btn), { a.onReady(r.id) }, loading = busy, enabled = !offline, leadingIcon = "check_circle")
            }
            NBButton(stringResource(R.string.sd_cancel_btn), { a.onAskCancel(r.id) }, style = BubuButtonStyle.Destructive, compact = true, enabled = !busy && !offline)
        }
    }
}

/** Confirm-before-cancel sheet: says plainly the passenger is told and a replacement is only searched, never promised. */
@Composable
private fun CancelSheet(busy: Boolean, a: SchedActions) {
    Box(Modifier.fillMaxSize().background(BubuColor.NavyDeep.copy(alpha = 0.6f)), contentAlignment = Alignment.BottomCenter) {
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(topStart = 34.dp, topEnd = 34.dp)).background(androidx.compose.ui.graphics.Color.White).navigationBarsPadding().padding(horizontal = 22.dp).padding(top = 12.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(Modifier.align(Alignment.CenterHorizontally).size(width = 44.dp, height = 5.dp).clip(RoundedCornerShape(3.dp)).background(BubuColor.OutlineVariant))
            Text(stringResource(R.string.sd_cancel_title), style = BubuType.heading)
            BubuNoticeBanner(stringResource(R.string.sd_cancel_body), BubuStatus.Warning, icon = "warning")
            NBButton(stringResource(R.string.sd_cancel_keep), a.onKeep, enabled = !busy)
            NBButton(stringResource(R.string.sd_cancel_confirm), a.onConfirmCancel, style = BubuButtonStyle.Destructive, compact = true, loading = busy)
        }
    }
}

// ============================================================================ driver notifications (deep links)
enum class NotifTarget { PROPOSALS, MINE, COMMISSION, NONE }

/** Where a commission notification opens. */
sealed class NotifDest {
    data class Payment(val id: String) : NotifDest()
    data class Pay(val settlementId: String?) : NotifDest()
    object Overdue : NotifDest()
    object Commission : NotifDest()
}

/** Where a driver notification type leads. The notification is information only: nothing is accepted from it. */
object DriverNotifRoute {
    fun target(type: NotificationType): NotifTarget = when (type) {
        NotificationType.NIGHT_DISPATCH_AVAILABLE, NotificationType.SCHEDULED_DIRECT_REQUEST, NotificationType.SCHEDULED_REPLACEMENT_NEEDED, NotificationType.SCHEDULED_PROPOSAL_LOST -> NotifTarget.PROPOSALS
        NotificationType.SCHEDULED_PROGRAMME_ACCEPTED, NotificationType.SCHEDULED_RIDE_REMINDER, NotificationType.SCHEDULED_READY_CHECK, NotificationType.SCHEDULED_PASSENGER_CANCELLED,
        NotificationType.SCHEDULED_RESCHEDULED, NotificationType.SCHEDULED_ASSIGNMENT_LOST -> NotifTarget.MINE
        else -> if (isCommission(type)) NotifTarget.COMMISSION else NotifTarget.NONE
    }
    fun isCommission(type: NotificationType) = type.name.startsWith("COMMISSION_")

    private fun str(data: kotlinx.serialization.json.JsonObject?, key: String) = (data?.get(key) as? kotlinx.serialization.json.JsonPrimitive)?.takeIf { it.isString }?.content?.takeIf { it.isNotBlank() }

    /** Payment events open that payment; reminders open the pay flow of the week; the overdue notice opens the "why blocked + 3 steps" screen. */
    fun commissionDest(type: NotificationType, data: kotlinx.serialization.json.JsonObject?): NotifDest {
        val payment = str(data, "payment_id"); val settlement = str(data, "settlement_id")
        return when (type) {
            NotificationType.COMMISSION_PAYMENT_SUBMITTED, NotificationType.COMMISSION_PAYMENT_APPROVED, NotificationType.COMMISSION_PAYMENT_REJECTED, NotificationType.COMMISSION_PAYMENT_NEEDS_INFO ->
                payment?.let { NotifDest.Payment(it) } ?: NotifDest.Commission
            NotificationType.COMMISSION_REMINDER_DUE_SOON, NotificationType.COMMISSION_REMINDER_DUE_TODAY -> NotifDest.Pay(settlement)
            NotificationType.COMMISSION_OVERDUE -> NotifDest.Overdue
            else -> NotifDest.Commission
        }
    }

    /** Server copy is already localised; this is only the fallback title when a notification arrives without one. */
    fun fallbackTitle(type: NotificationType): Int? = when (type) {
        NotificationType.COMMISSION_PAYMENT_SUBMITTED -> R.string.cp_n_submitted; NotificationType.COMMISSION_PAYMENT_APPROVED -> R.string.cp_n_approved
        NotificationType.COMMISSION_UNBLOCKED -> R.string.cp_n_unblocked; NotificationType.COMMISSION_PAYMENT_REJECTED -> R.string.cp_n_rejected
        NotificationType.COMMISSION_PAYMENT_NEEDS_INFO -> R.string.cp_n_needs_info; NotificationType.COMMISSION_REMINDER_DUE_SOON -> R.string.cp_n_due_soon
        NotificationType.COMMISSION_REMINDER_DUE_TODAY -> R.string.cp_n_due_today; NotificationType.COMMISSION_OVERDUE -> R.string.cp_n_overdue
        else -> null
    }
    fun icon(type: NotificationType): String = when (type) {
        NotificationType.SCHEDULED_READY_CHECK -> "check_circle"; NotificationType.SCHEDULED_PASSENGER_CANCELLED, NotificationType.SCHEDULED_ASSIGNMENT_LOST -> "cancel"
        NotificationType.SCHEDULED_RESCHEDULED, NotificationType.SCHEDULED_RIDE_REMINDER -> "schedule"; NotificationType.SCHEDULED_REPLACEMENT_NEEDED, NotificationType.SCHEDULED_PROPOSAL_LOST -> "directions_car"
        NotificationType.NIGHT_DISPATCH_AVAILABLE, NotificationType.SCHEDULED_DIRECT_REQUEST, NotificationType.SCHEDULED_PROGRAMME_ACCEPTED -> "event"
        NotificationType.PAYMENT -> "payment"
        NotificationType.COMMISSION_PAYMENT_SUBMITTED -> "upload_file"; NotificationType.COMMISSION_PAYMENT_APPROVED, NotificationType.COMMISSION_UNBLOCKED -> "check_circle"
        NotificationType.COMMISSION_PAYMENT_REJECTED -> "error"; NotificationType.COMMISSION_PAYMENT_NEEDS_INFO -> "help"
        NotificationType.COMMISSION_REMINDER_DUE_SOON, NotificationType.COMMISSION_REMINDER_DUE_TODAY -> "schedule"; NotificationType.COMMISSION_OVERDUE -> "warning"
        else -> "notifications"
    }
}

data class DriverNotifItem(val id: String, val title: String, val body: String, val read: Boolean, val type: NotificationType, val data: kotlinx.serialization.json.JsonObject? = null)
data class DriverNotifState(val items: List<DriverNotifItem> = emptyList(), val loading: Boolean = false, val offline: Boolean = false, val scheduledOn: Boolean = true)
data class DriverNotifActions(val onBack: () -> Unit = {}, val onOpen: (DriverNotifItem) -> Unit = {}, val onRefresh: () -> Unit = {})

@Composable
fun DriverNotificationsContent(s: DriverNotifState, a: DriverNotifActions) {
    NBDriverPage(stringResource(R.string.gs_notifications_title), onBack = a.onBack, backDescription = stringResource(R.string.gd_back), notice = { DriverOfflineStrip(s.offline) }) {
        Box(Modifier.bubuDeblur(s.loading && s.items.isEmpty())) {
            when {
                s.loading && s.items.isEmpty() -> Column(verticalArrangement = Arrangement.spacedBy(10.dp)) { SkeletonCard(); SkeletonCard(); SkeletonCard() }
                s.items.isEmpty() -> EmptyState(stringResource(R.string.gs_notifications_empty), body = stringResource(R.string.gs_notifications_empty_body), actionText = stringResource(R.string.gd_retry), onAction = a.onRefresh)
                else -> Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    s.items.forEachIndexed { i, n ->
                        val tgt = DriverNotifRoute.target(n.type); val link = tgt == NotifTarget.COMMISSION || (s.scheduledOn && tgt != NotifTarget.NONE)
                        BubuEnterItem(i) {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                NBListRow(n.title.ifBlank { DriverNotifRoute.fallbackTitle(n.type)?.let { stringResource(it) } ?: "" }, subtitle = n.body, icon = DriverNotifRoute.icon(n.type), onClick = { a.onOpen(n) }, trailing = { if (!n.read) BubuBadge(1) })
                                if (n.type == NotificationType.COMMISSION_PAYMENT_NEEDS_INFO) DriverChip(stringResource(R.string.cp_status_needs_info), bg = BubuColor.DangerSoft, fg = BubuColor.OnDangerSoft)
                                // Only a "View" action: it opens the app screen; nothing is accepted from a notification.
                                if (link) DriverTextButton(stringResource(R.string.sd_notif_view), { a.onOpen(n) })
                            }
                        }
                    }
                }
            }
        }
    }
}
