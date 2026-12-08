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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.foundation.layout.heightIn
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
    /** The passenger asked for a woman driver (the server shows such requests only to verified women drivers). */
    val womenOnly: Boolean = false,
    /** Server estimate: minutes from the driver to the pickup. */
    val pickupEtaMin: Int? = null,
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
    val blocked = state.commissionBlockedDzd != null
    DriverMapSheetScreen(
        mapHeight = 300.dp,
        map = { m ->
            DriverMapBackdrop(
                m, start = if (deliveryLike) Offset2(0.30f, 0.30f) else Offset2(0.35f, 0.32f), end = if (deliveryLike) Offset2(0.68f, 0.64f) else Offset2(0.63f, 0.64f),
                routeColor = if (state.kind == RequestKind.PARCEL || dz.kherja.app.ui.glass.BubuThemeMode.night) BubuColor.Blue else BubuColor.Burgundy,
                startColor = if (deliveryLike) BubuColor.Burgundy else BubuColor.Blue, endColor = if (deliveryLike) BubuColor.Blue else BubuColor.Burgundy, liveMap = liveMap
            )
        },
        topBar = {
            MapTopControls(
                leading = { GlassIconButton("arrow_back", actions.onBack, size = DriverTouchMin, mirror = true, contentDescription = stringResource(R.string.gd_back)) },
                center = {
                    when (state.kind) {
                        RequestKind.FOOD, RequestKind.GOODS -> MapPill(stringResource(R.string.gd_pill_moto), BubuColor.Burgundy, icon = "two_wheeler")
                        RequestKind.PARCEL -> MapPill(stringResource(R.string.gd_pill_pin_parcel), BubuColor.Blue, icon = "inventory_2")
                        RequestKind.RIDE -> MapPill(stringResource(R.string.gd_status_online), BubuColor.Success, dot = true)
                    }
                },
                trailing = { GlassIconButton("notifications", actions.onBell, size = DriverTouchMin, dot = state.unread > 0, contentDescription = stringResource(R.string.gd_notifications)) },
            )
        },
        sheet = {
            when (state.phase) {
                RequestPhase.NEW, RequestPhase.SENDING, RequestPhase.ERROR -> {
                    Text(
                        stringResource(when (state.kind) { RequestKind.RIDE -> R.string.gd_req_title_ride; RequestKind.PARCEL -> R.string.gd_req_title_parcel; RequestKind.FOOD -> R.string.gd_req_title_food; RequestKind.GOODS -> R.string.gd_req_title_goods }),
                        style = BubuType.heading, maxLines = 2
                    )
                    if (state.womenOnly) WomenBadge()
                    state.secondsLeft?.let { DriverCountdown(it, REQUEST_WINDOW_S, accent = if (deliveryLike) BubuColor.Burgundy else null) }
                    DriverOfflineStrip(state.offline)
                    if (blocked) BubuNoticeBanner(
                        stringResource(R.string.gd_blocked_banner, money(state.commissionBlockedDzd ?: 0.0)), BubuStatus.Danger, icon = "warning",
                        actionText = stringResource(R.string.gd_pay_now), onAction = actions.onPay
                    )
                    if (state.errorText != null) BubuInlineError(state.errorText)
                    // The three facts a driver decides on, large: money, how far to the passenger, how long the trip is.
                    FareHero(
                        label = stringResource(when (state.kind) { RequestKind.RIDE -> R.string.gd_proposed_fare; RequestKind.PARCEL -> R.string.gd_courier_fee; else -> R.string.gd_delivery_fee }),
                        price = money(state.priceDzd), accent = onTint, tint = accentTint, border = accent,
                    )
                    FactRow(
                        listOfNotNull(
                            state.fromHint?.let { stringResource(R.string.dv_label_pickup) to listOfNotNull(stringResource(R.string.dv_pickup_away, it), state.pickupEtaMin?.let { m -> stringResource(R.string.gd_min_approx, m) }).joinToString(" • ") },
                            requestTripFact(state)?.let { stringResource(R.string.dv_label_trip) to it },
                        )
                    )
                    RoutePairCard(
                        state.from, state.to,
                        fromColor = if (deliveryLike) BubuColor.Burgundy else BubuColor.Blue, toColor = if (deliveryLike) BubuColor.Blue else BubuColor.Burgundy,
                        fromIcon = if (deliveryLike) "restaurant" else null, toIcon = if (deliveryLike) "location_on" else null,
                    )
                    val who = state.itemLine ?: state.partyName
                    if (who != null || state.itemSub != null || state.partyRating != null) PartyLine(
                        title = who ?: stringResource(R.string.gd_passenger), subtitle = state.itemSub ?: state.partyRating?.let { stringResource(R.string.gd_passenger_rating, it) },
                        avatarName = if (state.kind == RequestKind.RIDE) (state.partyName ?: "") else null,
                    )
                }
                RequestPhase.ACCEPTED -> OutcomeBlock("check_circle", BubuTone.Success, R.string.gd_req_accepted, R.string.gd_req_accepted_body)
                RequestPhase.DECLINED -> OutcomeBlock("cancel", BubuTone.Neutral, R.string.gd_req_declined, R.string.gd_req_declined_body)
                RequestPhase.EXPIRED -> OutcomeBlock("timer", BubuTone.Warning, R.string.gd_req_expired, R.string.gd_req_expired_body)
                RequestPhase.CANCELLED -> OutcomeBlock("cancel", BubuTone.Danger, R.string.gd_req_cancelled, R.string.gd_req_cancelled_body)
                RequestPhase.TAKEN -> OutcomeBlock("error", BubuTone.Warning, R.string.gd_req_taken, R.string.gd_req_taken_body)
            }
        },
        actions = {
            when (state.phase) {
                RequestPhase.NEW, RequestPhase.SENDING, RequestPhase.ERROR -> {
                    val acceptText = when (state.kind) {
                        RequestKind.RIDE -> stringResource(R.string.dv_accept_fare, money(state.priceDzd))
                        else -> stringResource(R.string.gd_accept)
                    }
                    // ONE obvious tap: Accept. Blocked drivers get the same big slot, but it leads to paying (never a dead end).
                    DriverButton(
                        if (blocked) stringResource(R.string.gd_pay_now) else acceptText, if (blocked) actions.onPay else actions.onAccept,
                        style = if (blocked) BubuButtonStyle.Burgundy else burgundy(deliveryLike), loading = state.phase == RequestPhase.SENDING,
                        enabled = live && (state.secondsLeft ?: 1) > 0 && !state.offline,
                    )
                    if (state.kind == RequestKind.RIDE && !blocked) Text(stringResource(R.string.dv_accept_note), style = BubuType.bodySm.copy(color = BubuColor.TextSecondary), textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (state.canCounter && !blocked) DriverButton(stringResource(R.string.gd_propose_price), actions.onCounter, Modifier.weight(1f), style = BubuButtonStyle.Ghost, enabled = state.phase == RequestPhase.NEW, compact = true)
                        DriverButton(stringResource(R.string.gd_decline), actions.onDecline, Modifier.weight(1f), style = BubuButtonStyle.Destructive, enabled = state.phase != RequestPhase.SENDING, compact = true)
                    }
                }
                RequestPhase.ACCEPTED -> DriverButton(stringResource(R.string.gd_req_continue), actions.onContinue, style = burgundy(deliveryLike))
                else -> DriverButton(stringResource(R.string.gd_back_to_requests), actions.onBack, style = BubuButtonStyle.Glass)
            }
        }
    )
}

/** Trip length "4.8 km • ~9 min" (null when the server sent neither). */
@Composable
private fun requestTripFact(s: DriverRequestUi): String? {
    val parts = mutableListOf<String>()
    s.distanceKm?.let { parts += BubuFormat.distanceKm(it, bubuLang()) }
    s.durationMin?.let { parts += stringResource(R.string.gd_min_approx, it) }
    return parts.joinToString(" • ").ifBlank { null }
}

/** Small "Woman-driver request" badge: shown on requests the server only offers to verified women drivers. */
@Composable
fun WomenBadge(modifier: Modifier = Modifier) {
    Row(
        modifier.clip(RoundedCornerShape(BubuRadius.Pill)).background(BubuColor.LightBurgundy).border(1.dp, BubuColor.Burgundy.copy(alpha = 0.5f), RoundedCornerShape(BubuRadius.Pill)).padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        BubuIcon("person", size = 16.dp, tint = BubuColor.OnLightBurgundy, filled = true)
        Text(stringResource(R.string.dv_women_badge), style = BubuType.labelSm.copy(color = BubuColor.OnLightBurgundy), maxLines = 2)
    }
}

/** The fare, as large as the screen allows: this is the number the driver decides on. */
@Composable
fun FareHero(label: String, price: String, modifier: Modifier = Modifier, accent: Color = BubuColor.OnLightBlue, tint: Color = BubuColor.LightBlue, border: Color = BubuColor.Blue) {
    val shape = RoundedCornerShape(BubuRadius.Card)
    Column(
        modifier.fillMaxWidth().clip(shape).background(tint.copy(alpha = 0.45f)).border(1.dp, border.copy(alpha = 0.25f), shape).padding(horizontal = 16.dp, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(label, style = BubuType.label.copy(color = accent), maxLines = 1)
        Text(price, style = BubuType.displayLg.copy(color = accent), maxLines = 1)
    }
}

/** Up to two labelled facts side by side (label small, value label-weight): "Pickup · 1.4 km away", "Trip · 4.8 km • ~9 min". */
@Composable
fun FactRow(facts: List<Pair<String, String>>, modifier: Modifier = Modifier) {
    if (facts.isEmpty()) return
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        facts.forEach { (k, v) ->
            Column(Modifier.weight(1f)) {
                Text(k, style = BubuType.bodySm.copy(color = BubuColor.TextSecondary), maxLines = 1)
                Text(v, style = BubuType.label, maxLines = 2)
            }
        }
    }
}

@Composable
private fun PartyLine(title: String, subtitle: String?, avatarName: String?) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        if (avatarName != null) Box(Modifier.size(40.dp).clip(CircleShape).background(BubuColor.LightBlue), contentAlignment = Alignment.Center) { Text(initialsOf(avatarName), style = BubuType.label.copy(color = BubuColor.Blue)) }
        Column(Modifier.weight(1f)) {
            Text(title, style = BubuType.label, maxLines = 2)
            if (subtitle != null) Text(subtitle, style = BubuType.bodySm.copy(color = BubuColor.TextSecondary), maxLines = 2)
        }
    }
}

@Composable
private fun burgundy(b: Boolean) = if (b) BubuButtonStyle.Burgundy else BubuButtonStyle.Primary

private fun Offset2(x: Float, y: Float) = androidx.compose.ui.geometry.Offset(x, y)

@Composable
private fun OutcomeBlock(icon: String, tone: BubuTone, title: Int, body: Int) {
    DriverStatusHero(icon, stringResource(title), body = stringResource(body), tone = tone)
}

// ============================================================================ D37 / D45 / D70 — request queue (rides, parcels, goods, food)
data class DriverQueueRow(
    val id: String, val kind: RequestKind, val from: String, val to: String, val meta: String, val priceDzd: Double, val secondsLeft: Int? = null,
    /** Negotiation thread label ("Waiting for passenger" …) when this row is an offer the driver already made. */
    val badge: String? = null, val threadRideId: String? = null,
    /** Rides only: a one-tap "Accept" (offers the passenger's fare as-is; the passenger still makes the final choice). */
    val canAccept: Boolean = false,
    val womenOnly: Boolean = false,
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
    /** Row id currently being accepted (spinner on that row). */
    val acceptingId: String? = null,
    /** A trip is already running (e.g. the passenger just chose this driver): offer to open it from the list. */
    val activeTrip: Boolean = false,
    /** Result of a failed one-tap accept (shown above the list, never silently dropped). */
    val actionError: String? = null,
)

data class DriverQueueActions(
    val onAccept: (DriverQueueRow) -> Unit = {}, val onOpen: (DriverQueueRow) -> Unit = {}, val onResume: () -> Unit = {}, val onBack: () -> Unit = {}, val onRetry: () -> Unit = {}, val onPay: () -> Unit = {},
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
                if (state.activeTrip) BubuNoticeBanner(stringResource(R.string.gd_active_job_banner), BubuStatus.Info, icon = "directions_car", actionText = stringResource(R.string.gd_resume), onAction = actions.onResume)
                if (state.actionError != null) BubuInlineError(state.actionError)
                if (state.rows.any { it.canAccept }) Text(stringResource(R.string.dv_queue_hint), style = BubuType.bodySm.copy(color = BubuColor.TextSecondary))
            }
        },
    ) {
        Box(Modifier.fillMaxSize().bubuDeblur(state.loading && state.rows.isEmpty())) { when {
            state.loading && state.rows.isEmpty() -> Column(verticalArrangement = Arrangement.spacedBy(12.dp)) { repeat(3) { SkeletonCard(lines = 3) } }
            state.error != null && state.rows.isEmpty() -> ErrorState(state.error, body = null, retryText = stringResource(R.string.gd_retry), onRetry = actions.onRetry)
            state.rows.isEmpty() -> EmptyState(
                stringResource(if (state.online) R.string.gd_queue_empty else R.string.gd_queue_offline_title),
                body = stringResource(if (state.online) R.string.gd_queue_empty_body else R.string.gd_queue_offline_body),
                actionText = if (!state.online && state.commissionBlockedDzd == null && state.approved) stringResource(R.string.gd_go_online) else null, onAction = actions.onGoOnline
            )
            else -> LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp), contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = bottomInset)) {
                items(state.rows, key = { it.id }) { r ->
                    val m = dz.kherja.app.ui.glass.motion.bubuMotion()
                    Box(Modifier.animateItem(fadeInSpec = m.fadeInSpec(), placementSpec = m.placementSpec(), fadeOutSpec = m.fadeOutSpec())) { QueueRow(r, accepting = state.acceptingId == r.id, onAccept = { actions.onAccept(r) }) { actions.onOpen(r) } }
                }
            }
        } }
    }
}

@Composable
private fun QueueRow(r: DriverQueueRow, accepting: Boolean = false, onAccept: () -> Unit = {}, onClick: () -> Unit) {
    val food = r.kind == RequestKind.FOOD || r.kind == RequestKind.GOODS
    val (icon, bg, fg) = when (r.kind) {
        RequestKind.RIDE -> Triple("directions_car", BubuColor.LightBlue, BubuColor.OnLightBlue)
        RequestKind.PARCEL -> Triple("inventory_2", BubuColor.LightBlue, BubuColor.OnLightBlue)
        RequestKind.FOOD -> Triple("restaurant", BubuColor.LightBurgundy, BubuColor.Burgundy)
        RequestKind.GOODS -> Triple("two_wheeler", BubuColor.LightBurgundy, BubuColor.Burgundy)
    }
    GlassCard(Modifier.fillMaxWidth(), onClick = onClick, contentPadding = 14.dp) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(Modifier.size(44.dp).clip(RoundedCornerShape(BubuRadius.Md)).background(bg), contentAlignment = Alignment.Center) { BubuIcon(icon, size = 22.dp, tint = fg) }
                Column(Modifier.weight(1f)) {
                    Text(r.from, style = BubuType.label, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text("→ " + r.to, style = BubuType.body.copy(color = BubuColor.TextSecondary), maxLines = 2, overflow = TextOverflow.Ellipsis)
                    if (r.meta.isNotBlank()) Text(r.meta, style = BubuType.bodySm.copy(color = BubuColor.TextSecondary), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (r.womenOnly) WomenBadge(Modifier.padding(top = 6.dp))
                }
                Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(money(r.priceDzd), style = BubuType.priceSm.copy(color = if (food) BubuColor.Burgundy else BubuColor.OnLightBlue), maxLines = 1)
                    r.badge?.let { StatusBadge(it, BubuStatus.Info) }
                }
            }
            if (r.canAccept || r.secondsLeft != null) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                r.secondsLeft?.let { sec -> Text(stringResource(R.string.dv_expires_in, clockText(sec)), style = BubuType.bodySm.copy(color = countdownTone(sec)), modifier = Modifier.weight(1f), maxLines = 2) }
                    ?: Box(Modifier.weight(1f))
                if (r.canAccept) DriverButton(stringResource(R.string.dv_accept_short), onAccept, Modifier.weight(1f), style = if (food) BubuButtonStyle.Burgundy else BubuButtonStyle.Primary, loading = accepting, compact = true)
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
            val canSend = !state.offline && state.myFareDzd in state.minDzd..state.maxDzd
            // When the passenger countered, agreeing to THEIR price is the big obvious action; your own counter is the second choice.
            if (state.passengerCounterDzd != null) {
                DriverButton(stringResource(R.string.gd_accept_amount, money(state.passengerCounterDzd)), actions.onAcceptPassenger, enabled = !sending && !state.offline)
                DriverButton(stringResource(R.string.gd_send_counter, money(state.myFareDzd)), actions.onSend, style = BubuButtonStyle.Glass, loading = sending, enabled = canSend, compact = true)
            } else DriverButton(stringResource(R.string.gd_send_counter, money(state.myFareDzd)), actions.onSend, loading = sending, enabled = canSend)
            DriverButton(stringResource(R.string.gd_reject), actions.onReject, style = BubuButtonStyle.Destructive, enabled = !sending, compact = true)
        }
    ) {
        if (state.secondsLeft != null) DriverCountdown(state.secondsLeft, REQUEST_WINDOW_S)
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
                            Modifier.weight(1f).heightIn(min = DriverTouchMin).clip(RoundedCornerShape(BubuRadius.Pill)).background(BubuColor.LightBlue).border(1.5.dp, BubuColor.Blue.copy(alpha = 0.55f), RoundedCornerShape(BubuRadius.Pill)).pressScale({ actions.onQuick(q) }).semantics { role = Role.Button },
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
        Modifier.size(DriverTouchMin).semantics { contentDescription = description; role = Role.Button }.alpha(if (enabled) 1f else 0.45f).clip(CircleShape).background(if (primary) BubuColor.Blue else BubuColor.LightBlue).border(1.5.dp, if (primary) BubuColor.Blue else BubuColor.Blue.copy(alpha = 0.55f), CircleShape)
            .pressScale({ if (enabled) onClick() }),
        contentAlignment = Alignment.Center
    ) { BubuIcon(icon, size = 24.dp, tint = if (primary) Color.White else BubuColor.Navy) }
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
                CounterUiPhase.ACCEPTED -> DriverButton(stringResource(R.string.gd_req_continue), actions.onContinue)
                CounterUiPhase.REJECTED, CounterUiPhase.EXPIRED, CounterUiPhase.CLOSED_OTHER, CounterUiPhase.CANCELLED_RIDE -> {
                    DriverButton(stringResource(R.string.gd_back_to_requests), actions.onBack)
                }
                CounterUiPhase.FAILED -> {
                    DriverButton(stringResource(R.string.gd_retry), actions.onRetry)
                    DriverButton(stringResource(R.string.gd_back_to_requests), actions.onBack, style = BubuButtonStyle.Glass, compact = true)
                }
                else -> DriverButton(stringResource(R.string.gd_withdraw_offer), actions.onBack, style = BubuButtonStyle.Glass)
            }
        }
    ) {
        Spacer(Modifier.height(48.dp))
        DriverStatusHero(icon, stringResource(title), body = stringResource(body), tone = tone)
        if (state.phase == CounterUiPhase.WAITING || state.phase == CounterUiPhase.SENDING) Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) { BubuSpinner(); state.secondsLeft?.let { DriverChip(clockText(it)) } }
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

/** Real server window: driver requests live 120 s from creation and every offer thread 120 s from its last move (backend OFFER_TTL_SEC / expires_at). */
const val REQUEST_WINDOW_S = 120
