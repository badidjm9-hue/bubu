package dz.kherja.app.ui.screens.driver.glass

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dz.kherja.app.R
import dz.kherja.app.ui.glass.*

// ============================================================================ D22–D25 / D38–D40 / D45–D47 — incoming request (ride, food, goods, parcel)
enum class RequestKind { RIDE, PARCEL, FOOD, GOODS }

enum class RequestPhase { NEW, SENDING, ACCEPTED, DECLINED, EXPIRED, CANCELLED, TAKEN, ERROR }

data class DriverRequestUi(
    val kind: RequestKind = RequestKind.RIDE,
    val id: String = "",
    val distanceKm: Double? = null,
    val durationMin: Int? = null,
    val from: String = "",
    val to: String = "",
    /** "1.1 km away" appended to the pickup line when the server knows the distance to pickup. */
    val fromHint: String? = null,
    val partyName: String? = null,
    val partyRating: String? = null,
    /** Parcel / food summary line ("Medium Box (2.4 kg)", "2x Double Smash Meal"). */
    val itemLine: String? = null,
    val itemSub: String? = null,
    val priceDzd: Double = 0.0,
    val secondsLeft: Int? = null,
    val phase: RequestPhase = RequestPhase.NEW,
    val errorText: String? = null,
    val offline: Boolean = false,
    val commissionBlockedDzd: Double? = null,
    val canCounter: Boolean = false,
    val unread: Int = 0,
)

data class DriverRequestActions(
    val onAccept: () -> Unit = {}, val onDecline: () -> Unit = {}, val onCounter: () -> Unit = {}, val onBack: () -> Unit = {},
    val onBell: () -> Unit = {}, val onPay: () -> Unit = {}, val onContinue: () -> Unit = {}, val onRetry: () -> Unit = {},
)

@Composable
fun DriverRequestContent(state: DriverRequestUi, actions: DriverRequestActions, liveMap: (@Composable (Modifier) -> Unit)? = null) {
    val deliveryLike = state.kind == RequestKind.FOOD
    val accent = if (deliveryLike) BubuColor.Burgundy else BubuColor.Blue
    val accentTint = if (deliveryLike) BubuColor.LightBurgundy else BubuColor.LightBlue
    val onTint = if (deliveryLike) BubuColor.OnLightBurgundy else BubuColor.OnLightBlue
    val live = state.phase == RequestPhase.NEW || state.phase == RequestPhase.SENDING
    DriverMapSheetScreen(
        map = { m ->
            DriverMapBackdrop(
                m, start = if (deliveryLike) Offset2(0.30f, 0.30f) else Offset2(0.35f, 0.32f), end = if (deliveryLike) Offset2(0.68f, 0.64f) else Offset2(0.63f, 0.64f),
                routeColor = if (state.kind == RequestKind.PARCEL) BubuColor.Blue else BubuColor.Burgundy,
                startColor = if (deliveryLike) BubuColor.Burgundy else BubuColor.Blue, endColor = if (deliveryLike) BubuColor.Blue else BubuColor.Burgundy, liveMap = liveMap
            )
        },
        topBar = {
            MapTopControls(
                leading = { GlassIconButton("arrow_back", actions.onBack, mirror = true, contentDescription = stringResource(R.string.gd_back)) },
                center = {
                    when (state.kind) {
                        RequestKind.FOOD, RequestKind.GOODS -> MapPill(stringResource(R.string.gd_pill_moto), BubuColor.Burgundy, icon = "two_wheeler")
                        RequestKind.PARCEL -> MapPill(stringResource(R.string.gd_pill_pin_parcel), BubuColor.Blue, icon = "inventory_2")
                        RequestKind.RIDE -> MapPill(stringResource(R.string.gd_status_online), BubuColor.Success, dot = true)
                    }
                },
                trailing = { GlassIconButton("notifications", actions.onBell, dot = state.unread > 0, contentDescription = stringResource(R.string.gd_notifications)) },
            )
        },
        sheet = {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                when (state.phase) {
                    RequestPhase.NEW, RequestPhase.SENDING, RequestPhase.ERROR -> {
                        SheetHeader(
                            stringResource(when (state.kind) { RequestKind.RIDE -> R.string.gd_req_title_ride; RequestKind.PARCEL -> R.string.gd_req_title_parcel; RequestKind.FOOD -> R.string.gd_req_title_food; RequestKind.GOODS -> R.string.gd_req_title_goods }),
                            requestMeta(state),
                            chip = { state.secondsLeft?.let { DriverChip("${it}s", bg = accentTint, fg = onTint) } }
                        )
                        DriverOfflineStrip(state.offline)
                        if (state.commissionBlockedDzd != null) BubuNoticeBanner(
                            stringResource(R.string.gd_blocked_banner, money(state.commissionBlockedDzd)), BubuStatus.Danger, icon = "warning",
                            actionText = stringResource(R.string.gd_pay_now), onAction = actions.onPay
                        )
                        if (state.errorText != null) BubuInlineError(state.errorText)
                        RoutePairCard(
                            state.from + (state.fromHint?.let { " ($it)" } ?: ""), state.to,
                            fromColor = if (deliveryLike) BubuColor.Burgundy else BubuColor.Blue, toColor = if (deliveryLike) BubuColor.Blue else BubuColor.Burgundy,
                            fromIcon = if (deliveryLike) "restaurant" else null, toIcon = if (deliveryLike) "location_on" else null,
                        )
                        PartyFareCard(
                            title = state.itemLine ?: state.partyName ?: stringResource(R.string.gd_passenger),
                            subtitle = state.itemSub ?: state.partyRating?.let { stringResource(R.string.gd_passenger_rating, it) },
                            priceLabel = stringResource(when (state.kind) { RequestKind.RIDE -> R.string.gd_proposed_fare; RequestKind.PARCEL -> R.string.gd_courier_fee; else -> R.string.gd_delivery_fee }),
                            price = money(state.priceDzd), accent = onTint, tint = accentTint, border = accent,
                            avatarName = if (state.kind == RequestKind.RIDE) (state.partyName ?: "") else null,
                        )
                    }
                    RequestPhase.ACCEPTED -> OutcomeBlock("check_circle", BubuTone.Success, R.string.gd_req_accepted, R.string.gd_req_accepted_body)
                    RequestPhase.DECLINED -> OutcomeBlock("cancel", BubuTone.Neutral, R.string.gd_req_declined, R.string.gd_req_declined_body)
                    RequestPhase.EXPIRED -> OutcomeBlock("timer", BubuTone.Warning, R.string.gd_req_expired, R.string.gd_req_expired_body)
                    RequestPhase.CANCELLED -> OutcomeBlock("cancel", BubuTone.Danger, R.string.gd_req_cancelled, R.string.gd_req_cancelled_body)
                    RequestPhase.TAKEN -> OutcomeBlock("error", BubuTone.Warning, R.string.gd_req_taken, R.string.gd_req_taken_body)
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                when (state.phase) {
                    RequestPhase.NEW, RequestPhase.SENDING, RequestPhase.ERROR -> {
                        val acceptText = when (state.kind) {
                            RequestKind.RIDE -> stringResource(R.string.gd_offer_fare, money(state.priceDzd))
                            else -> stringResource(R.string.gd_accept)
                        }
                        val blocked = state.commissionBlockedDzd != null
                        DeclineAcceptRow(
                            stringResource(R.string.gd_decline), actions.onDecline,
                            if (blocked) stringResource(R.string.gd_pay_now) else acceptText, if (blocked) actions.onPay else actions.onAccept,
                            burgundy = deliveryLike, loading = state.phase == RequestPhase.SENDING, enabled = live && (state.secondsLeft ?: 1) > 0,
                        )
                        if (state.canCounter && !blocked) BubuButton(stringResource(R.string.gd_propose_price), actions.onCounter, style = BubuButtonStyle.Ghost, height = 44.dp, enabled = state.phase == RequestPhase.NEW)
                    }
                    RequestPhase.ACCEPTED -> BubuButton(stringResource(R.string.gd_req_continue), actions.onContinue, style = burgundy(deliveryLike), height = 48.dp)
                    else -> BubuButton(stringResource(R.string.gd_back_to_requests), actions.onBack, style = BubuButtonStyle.Glass, height = 48.dp)
                }
            }
        }
    )
}

@Composable
private fun burgundy(b: Boolean) = if (b) BubuButtonStyle.Burgundy else BubuButtonStyle.Primary

private fun Offset2(x: Float, y: Float) = androidx.compose.ui.geometry.Offset(x, y)

@Composable
private fun requestMeta(s: DriverRequestUi): String {
    val parts = mutableListOf<String>()
    s.distanceKm?.let { parts += BubuFormat.distanceKm(it, bubuLang()) }
    s.durationMin?.let { parts += stringResource(R.string.gd_min_approx, it) }
    parts += stringResource(when (s.kind) { RequestKind.RIDE -> R.string.gd_meta_ride; RequestKind.PARCEL -> R.string.gd_meta_parcel; RequestKind.FOOD -> R.string.gd_meta_cash; RequestKind.GOODS -> R.string.gd_meta_goods })
    return parts.joinToString(" • ")
}

@Composable
private fun OutcomeBlock(icon: String, tone: BubuTone, title: Int, body: Int) {
    DriverStatusHero(icon, stringResource(title), body = stringResource(body), tone = tone)
}

// ============================================================================ D37 / D45 / D70 — request queue (rides, parcels, goods, food)
data class DriverQueueRow(
    val id: String, val kind: RequestKind, val from: String, val to: String, val meta: String, val priceDzd: Double, val secondsLeft: Int? = null,
    /** Negotiation thread label ("Waiting for passenger" …) when this row is an offer the driver already made. */
    val badge: String? = null, val threadRideId: String? = null,
)

data class DriverQueueState(
    val rows: List<DriverQueueRow> = emptyList(),
    val loading: Boolean = false,
    val error: String? = null,
    val offline: Boolean = false,
    val online: Boolean = true,
    val commissionBlockedDzd: Double? = null,
    val approved: Boolean = true,
    val title: String? = null,
)

data class DriverQueueActions(
    val onOpen: (DriverQueueRow) -> Unit = {}, val onBack: () -> Unit = {}, val onRetry: () -> Unit = {}, val onPay: () -> Unit = {},
    val onGoOnline: () -> Unit = {}, val onDocuments: () -> Unit = {}, val onRefresh: () -> Unit = {},
)

@Composable
fun DriverQueueContent(state: DriverQueueState, actions: DriverQueueActions, bottomInset: androidx.compose.ui.unit.Dp = 16.dp) {
    DriverFormPage(
        title = state.title ?: stringResource(R.string.gd_queue_title), onBack = actions.onBack, centered = false, scroll = false,
        backDescription = stringResource(R.string.gd_back),
        trailing = { GlassIconButton("refresh", actions.onRefresh, contentDescription = stringResource(R.string.gd_refresh)) },
        notice = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                DriverOfflineStrip(state.offline)
                if (state.commissionBlockedDzd != null) BubuNoticeBanner(
                    stringResource(R.string.gd_blocked_banner, money(state.commissionBlockedDzd)), BubuStatus.Danger, icon = "warning",
                    actionText = stringResource(R.string.gd_pay_now), onAction = actions.onPay
                )
                if (!state.approved) BubuNoticeBanner(stringResource(R.string.gd_banner_pending_docs), BubuStatus.Warning, icon = "description", actionText = stringResource(R.string.gd_open), onAction = actions.onDocuments)
            }
        },
    ) {
        when {
            state.loading && state.rows.isEmpty() -> Column(verticalArrangement = Arrangement.spacedBy(12.dp)) { repeat(3) { SkeletonCard(lines = 3) } }
            state.error != null && state.rows.isEmpty() -> ErrorState(state.error, body = null, retryText = stringResource(R.string.gd_retry), onRetry = actions.onRetry)
            state.rows.isEmpty() -> EmptyState(
                stringResource(if (state.online) R.string.gd_queue_empty else R.string.gd_queue_offline_title),
                body = stringResource(if (state.online) R.string.gd_queue_empty_body else R.string.gd_queue_offline_body),
                actionText = if (!state.online && state.commissionBlockedDzd == null && state.approved) stringResource(R.string.gd_go_online) else null, onAction = actions.onGoOnline
            )
            else -> LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp), contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = bottomInset)) {
                items(state.rows, key = { it.id }) { r -> QueueRow(r) { actions.onOpen(r) } }
            }
        }
    }
}

@Composable
private fun QueueRow(r: DriverQueueRow, onClick: () -> Unit) {
    val food = r.kind == RequestKind.FOOD || r.kind == RequestKind.GOODS
    val (icon, bg, fg) = when (r.kind) {
        RequestKind.RIDE -> Triple("directions_car", BubuColor.LightBlue, BubuColor.OnLightBlue)
        RequestKind.PARCEL -> Triple("inventory_2", BubuColor.LightBlue, BubuColor.OnLightBlue)
        RequestKind.FOOD -> Triple("restaurant", BubuColor.LightBurgundy, BubuColor.Burgundy)
        RequestKind.GOODS -> Triple("two_wheeler", BubuColor.LightBurgundy, BubuColor.Burgundy)
    }
    GlassCard(Modifier.fillMaxWidth(), onClick = onClick, contentPadding = 14.dp) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.size(40.dp).clip(RoundedCornerShape(BubuRadius.Md)).background(bg), contentAlignment = Alignment.Center) { BubuIcon(icon, size = 20.dp, tint = fg) }
            Column(Modifier.weight(1f)) {
                Text(r.from, style = BubuType.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("→ " + r.to, style = BubuType.bodySm.copy(color = BubuColor.TextSecondary), maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (r.meta.isNotBlank()) Text(r.meta, style = BubuType.bodySm.copy(color = BubuColor.TextTertiary), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(money(r.priceDzd), style = BubuType.priceSm.copy(color = if (food) BubuColor.Burgundy else BubuColor.OnLightBlue), maxLines = 1)
                r.badge?.let { StatusBadge(it, BubuStatus.Info) }
                r.secondsLeft?.let { DriverChip("${it}s", bg = if (food) BubuColor.LightBurgundy else BubuColor.LightBlue, fg = if (food) BubuColor.OnLightBurgundy else BubuColor.OnLightBlue) }
            }
        }
    }
}

// ============================================================================ D26 — counter-offer
data class NegotiationEntry(val time: String, val text: String, val highlight: Boolean = false)

enum class CounterUiPhase { COMPOSE, SENDING, WAITING, ACCEPTED, REJECTED, FAILED, EXPIRED, CLOSED_OTHER, CANCELLED_RIDE }

data class DriverCounterUi(
    val passengerFareDzd: Double = 0.0,
    val from: String = "",
    val to: String = "",
    val myFareDzd: Double = 0.0,
    val minDzd: Double = 0.0,
    val maxDzd: Double = 0.0,
    val quick: List<Double> = emptyList(),
    val history: List<NegotiationEntry> = emptyList(),
    /** A pending counter from the passenger the driver may accept as-is. */
    val passengerCounterDzd: Double? = null,
    val phase: CounterUiPhase = CounterUiPhase.COMPOSE,
    val awaiting: Boolean = false,
    /** Seconds until the thread expires (server expires_at), null when unknown. */
    val secondsLeft: Int? = null,
    /** Thread is driver_accepted: the driver agreed and now waits for the passenger to confirm. */
    val awaitingConfirm: Boolean = false,
    val errorText: String? = null,
    val offline: Boolean = false,
)

data class DriverCounterActions(
    val onBack: () -> Unit = {}, val onMinus: () -> Unit = {}, val onPlus: () -> Unit = {}, val onQuick: (Double) -> Unit = {},
    val onSend: () -> Unit = {}, val onReject: () -> Unit = {}, val onAcceptPassenger: () -> Unit = {}, val onRetry: () -> Unit = {},
    val onContinue: () -> Unit = {}, val onAgain: () -> Unit = {},
)

@Composable
fun DriverCounterContent(state: DriverCounterUi, actions: DriverCounterActions) {
    val sending = state.phase == CounterUiPhase.SENDING
    DriverFormPage(
        title = stringResource(R.string.gd_counter_title), onBack = actions.onBack, backDescription = stringResource(R.string.gd_back),
        notice = { DriverOfflineStrip(state.offline) },
        footer = {
            BubuButton(stringResource(R.string.gd_send_counter, money(state.myFareDzd)), actions.onSend, height = 48.dp, loading = sending, enabled = !state.offline && state.myFareDzd in state.minDzd..state.maxDzd)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                BubuButton(stringResource(R.string.gd_reject), actions.onReject, Modifier.weight(1f), style = BubuButtonStyle.Destructive, height = 40.dp, enabled = !sending)
                if (state.passengerCounterDzd != null) SuccessSoftButton(stringResource(R.string.gd_accept_amount, money(state.passengerCounterDzd)), actions.onAcceptPassenger, Modifier.weight(1f))
            }
        }
    ) {
        if (state.secondsLeft != null) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) { DriverChip("${state.secondsLeft}s") } else Spacer(Modifier.height(48.dp))
        WhiteCard(padding = 20.dp) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.gd_passenger_offer), style = BubuType.bodySm.copy(color = BubuColor.TextSecondary))
                    Text(money(state.passengerFareDzd), style = BubuType.display.copy(fontSize = 26.sp), maxLines = 1)
                }
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                    Text(stringResource(R.string.gd_route), style = BubuType.bodySm.copy(color = BubuColor.TextSecondary))
                    Text("${state.from} → ${state.to}", style = BubuType.body, maxLines = 2, textAlign = TextAlign.End)
                }
            }
        }
        WhiteCard(padding = 20.dp) {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Text(stringResource(R.string.gd_your_counter), style = BubuType.label.copy(color = BubuColor.OnLightBlue))
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                    RoundStep("remove", false, actions.onMinus, state.myFareDzd > state.minDzd, stringResource(R.string.gd_decrease))
                    Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(BubuFormat.number(state.myFareDzd.toLong(), bubuLang()), style = BubuType.displayLg, maxLines = 1)
                        Text(BubuFormat.currency(bubuLang()), style = BubuType.bodyLg.copy(color = BubuColor.TextSecondary), modifier = Modifier.padding(bottom = 8.dp))
                    }
                    RoundStep("add", true, actions.onPlus, state.myFareDzd < state.maxDzd, stringResource(R.string.gd_increase))
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    state.quick.forEach { q ->
                        Box(
                            Modifier.weight(1f).height(32.dp).clip(RoundedCornerShape(BubuRadius.Pill)).background(BubuColor.LightBlue).pressScale({ actions.onQuick(q) }),
                            contentAlignment = Alignment.Center
                        ) { Text(money(q), style = BubuType.labelMd.copy(color = BubuColor.OnLightBlue), maxLines = 1) }
                    }
                }
                if (state.errorText != null) BubuInlineError(state.errorText)
            }
        }
        if (state.history.isNotEmpty()) WhiteCard(padding = 16.dp) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Text(stringResource(R.string.gd_negotiation_history), style = BubuType.label, modifier = Modifier.weight(1f))
                if (state.awaiting) StatusBadge(stringResource(R.string.gd_awaiting_selection), BubuStatus.Warning)
            }
            Spacer(Modifier.height(6.dp))
            state.history.forEach {
                Text("${it.time} • ${it.text}", style = BubuType.body.copy(color = if (it.highlight) BubuColor.Blue else BubuColor.TextSecondary), modifier = Modifier.padding(vertical = 3.dp))
            }
        }
    }
}

@Composable
private fun RoundStep(icon: String, primary: Boolean, onClick: () -> Unit, enabled: Boolean, description: String) {
    Box(
        Modifier.size(48.dp).semantics { contentDescription = description }.alpha(if (enabled) 1f else 0.45f).clip(CircleShape).background(if (primary) BubuColor.Blue else BubuColor.LightBlue)
            .pressScale({ if (enabled) onClick() }, pressed = 0.94f),
        contentAlignment = Alignment.Center
    ) { BubuIcon(icon, size = 24.dp, tint = if (primary) Color.White else BubuColor.Navy) }
}

@Composable
fun SuccessSoftButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, height: androidx.compose.ui.unit.Dp = 40.dp) {
    Box(
        modifier.height(height).clip(RoundedCornerShape(BubuRadius.Pill)).background(BubuColor.SuccessSoft).pressScale(onClick, pressed = 0.98f),
        contentAlignment = Alignment.Center
    ) { Text(text, style = BubuType.button.copy(color = BubuColor.OnSuccessSoft), maxLines = 1) }
}

// ============================================================================ D27–D29 — waiting / accepted / rejected
@Composable
fun DriverCounterStatusContent(state: DriverCounterUi, actions: DriverCounterActions) {
    val (icon, tone, title, body) = when (state.phase) {
        CounterUiPhase.ACCEPTED -> Quad("check_circle", BubuTone.Success, R.string.gd_counter_accepted, R.string.gd_counter_accepted_body)
        CounterUiPhase.REJECTED -> Quad("cancel", BubuTone.Danger, R.string.gd_counter_rejected, R.string.gd_counter_rejected_body)
        CounterUiPhase.FAILED -> Quad("error", BubuTone.Danger, R.string.gd_counter_failed, R.string.gd_counter_failed_body)
        CounterUiPhase.CANCELLED_RIDE -> Quad("cancel", BubuTone.Danger, R.string.gd_counter_ride_cancelled, R.string.gd_counter_ride_cancelled_body)
        CounterUiPhase.CLOSED_OTHER -> Quad("info", BubuTone.Neutral, R.string.gd_counter_closed, R.string.gd_counter_closed_body)
        CounterUiPhase.EXPIRED -> Quad("timer", BubuTone.Warning, R.string.gd_counter_expired, R.string.gd_counter_expired_body)
        else -> if (state.awaitingConfirm) Quad("hourglass_top", BubuTone.Info, R.string.gd_counter_waiting_confirm, R.string.gd_counter_waiting_confirm_body)
        else Quad("hourglass_top", BubuTone.Info, R.string.gd_counter_waiting, R.string.gd_counter_waiting_body)
    }
    DriverFormPage(
        title = stringResource(R.string.gd_counter_title), onBack = actions.onBack, backDescription = stringResource(R.string.gd_back),
        notice = { DriverOfflineStrip(state.offline) },
        footer = {
            when (state.phase) {
                CounterUiPhase.ACCEPTED -> BubuButton(stringResource(R.string.gd_req_continue), actions.onContinue, height = 48.dp)
                CounterUiPhase.REJECTED, CounterUiPhase.EXPIRED, CounterUiPhase.CLOSED_OTHER, CounterUiPhase.CANCELLED_RIDE -> {
                    BubuButton(stringResource(R.string.gd_back_to_requests), actions.onBack, height = 48.dp)
                }
                CounterUiPhase.FAILED -> {
                    BubuButton(stringResource(R.string.gd_retry), actions.onRetry, height = 48.dp)
                    BubuButton(stringResource(R.string.gd_back_to_requests), actions.onBack, style = BubuButtonStyle.Glass, height = 48.dp)
                }
                else -> BubuButton(stringResource(R.string.gd_withdraw_offer), actions.onBack, style = BubuButtonStyle.Glass, height = 48.dp)
            }
        }
    ) {
        Spacer(Modifier.height(48.dp))
        DriverStatusHero(icon, stringResource(title), body = stringResource(body), tone = tone)
        if (state.phase == CounterUiPhase.WAITING || state.phase == CounterUiPhase.SENDING) Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) { BubuSpinner(); state.secondsLeft?.let { DriverChip("${it}s") } }
        }
        WhiteCard(padding = 20.dp) {
            LabeledAmountRow(stringResource(R.string.gd_passenger_offer), money(state.passengerFareDzd))
            Spacer(Modifier.height(8.dp))
            LabeledAmountRow(stringResource(R.string.gd_your_counter_short), money(state.myFareDzd), valueColor = BubuColor.Blue)
            Spacer(Modifier.height(8.dp))
            LabeledAmountRow(stringResource(R.string.gd_route), "${state.from} → ${state.to}")
        }
    }
}

private data class Quad(val a: String, val b: BubuTone, val c: Int, val d: Int)
