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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.toMutableStateList
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.selected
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
import androidx.compose.ui.graphics.graphicsLayer
import kotlinx.coroutines.launch
import dz.kherja.app.ui.glass.*
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.getValue
import androidx.compose.ui.text.font.FontWeight
import dz.kherja.app.ui.glass.motion.AnimatedAmount
import dz.kherja.app.ui.glass.motion.BubuEnterItem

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
    /** Suggested counter prices (CounterSuggestions: +5/+10/+15 % of the proposed price, rounded to 5 DA); empty when the flow allows no counter. */
    val suggestions: List<Double> = emptyList(),
)

data class DriverRequestActions(
    val onAccept: () -> Unit = {}, val onDecline: () -> Unit = {}, val onCounter: () -> Unit = {}, val onBack: () -> Unit = {},
    val onBell: () -> Unit = {}, val onPay: () -> Unit = {}, val onContinue: () -> Unit = {}, val onRetry: () -> Unit = {}, val onSuggest: (Double) -> Unit = {},
)

@Composable
fun DriverRequestContent(state: DriverRequestUi, actions: DriverRequestActions, liveMap: (@Composable (Modifier) -> Unit)? = null) {
    val deliveryLike = state.kind == RequestKind.FOOD
    val accent = if (deliveryLike) BubuColor.Burgundy else BubuColor.Blue
    val live = state.phase == RequestPhase.NEW || state.phase == RequestPhase.SENDING
    val blocked = state.commissionBlockedDzd != null
    DriverMapSheetScreen(
        mapHeight = if (state.kind == RequestKind.RIDE && state.canCounter) 280.dp else 420.dp,
        map = { m ->
            DriverMapBackdrop(
                m, start = if (deliveryLike) Offset2(0.23f, 0.71f) else Offset2(0.23f, 0.71f), end = Offset2(0.77f, 0.20f),
                routeColor = BubuColor.BlueSoft,
                startColor = BubuColor.Blue, endColor = BubuColor.Navy, liveMap = liveMap
            )
        },
        topBar = {
            MapTopControls(
                leading = { DarkRoundButton("arrow_back", actions.onBack, stringResource(R.string.gd_back), mirror = true) },
                center = {
                    val label = when (state.kind) {
                        RequestKind.FOOD, RequestKind.GOODS -> stringResource(R.string.gd_pill_moto)
                        RequestKind.PARCEL -> stringResource(R.string.gd_pill_pin_parcel)
                        RequestKind.RIDE -> stringResource(R.string.gd_status_online)
                    }
                    Row(
                        Modifier.heightIn(min = 44.dp).clip(RoundedCornerShape(BubuRadius.Pill)).background(Color(0xEBFFFFFF)).border(1.dp, Color(0xFFE7E4DF), RoundedCornerShape(BubuRadius.Pill)).padding(horizontal = 16.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(Modifier.size(10.dp).clip(CircleShape).background(Color(0xFF0F6E5C)))
                        Text(label, style = BubuType.label.copy(color = BubuColor.Navy, fontWeight = FontWeight.Bold), maxLines = 1)
                    }
                },
                trailing = { DarkRoundButton("notifications", actions.onBell, stringResource(R.string.gd_notifications), dot = state.unread > 0) },
            )
        },
        sheet = {
            when (state.phase) {
                RequestPhase.NEW, RequestPhase.SENDING, RequestPhase.ERROR -> {
                    BubuEnterItem(0) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    stringResource(when (state.kind) { RequestKind.RIDE -> R.string.gd_req_title_ride; RequestKind.PARCEL -> R.string.gd_req_title_parcel; RequestKind.FOOD -> R.string.gd_req_title_food; RequestKind.GOODS -> R.string.gd_req_title_goods }).uppercase(),
                                    style = BubuType.label.copy(color = accent, fontWeight = FontWeight.Bold, letterSpacing = 0.5.sp), maxLines = 2
                                )
                                Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    AnimatedAmount(state.priceDzd, BubuFormat.number(state.priceDzd.toLong(), bubuLang()), BubuType.displayLg.copy(fontSize = 46.sp, lineHeight = 50.sp, fontWeight = FontWeight.ExtraBold, color = BubuColor.Navy))
                                    Text(BubuFormat.currency(bubuLang()), style = BubuType.section.copy(color = accent, fontSize = 22.sp), modifier = Modifier.padding(bottom = 6.dp), maxLines = 1)
                                }
                            }
                            state.secondsLeft?.let { OfferRing(it, REQUEST_WINDOW_S, if (deliveryLike) BubuColor.Burgundy else BubuColor.Blue) }
                        }
                    }
                    DriverOfflineStrip(state.offline)
                    if (blocked) BlockedBanner(state.commissionBlockedDzd, actions.onPay)
                    if (state.errorText != null) BubuInlineError(state.errorText)
                    BubuEnterItem(1) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            state.distanceKm?.let { InfoPill("navigation", BubuFormat.distanceKm(it, bubuLang()), Modifier.weight(1f)) }
                            state.durationMin?.let { InfoPill("schedule", stringResource(R.string.gd_min_short, it), Modifier.weight(1f)) }
                            if (state.womenOnly) InfoPill("shield", stringResource(R.string.dv_women_badge), Modifier.weight(1.4f), violet = true)
                        }
                    }
                    BubuEnterItem(2) {
                        OfferRoute(
                            state.from, state.to,
                            pickupNote = state.fromHint?.let { listOfNotNull(stringResource(R.string.dv_pickup_away, it), state.pickupEtaMin?.let { m -> stringResource(R.string.gd_min_approx, m) }).joinToString(" \u00B7 ") },
                            who = state.itemLine ?: state.partyName, sub = state.itemSub ?: state.partyRating?.let { stringResource(R.string.gd_passenger_rating, it) },
                        )
                    }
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
                    if (state.kind == RequestKind.RIDE && !blocked) Text(stringResource(R.string.dv_accept_note), style = BubuType.bodySm.copy(color = BubuColor.TextSecondary), textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                    if (state.kind == RequestKind.RIDE && !blocked) {
                        // Stage detail: big lime "Accepter pour X DA", three suggested counters + free amount, then Fermer.
                        DriverButton(acceptText, actions.onAccept, style = BubuButtonStyle.Lime, loading = state.phase == RequestPhase.SENDING, enabled = live && (state.secondsLeft ?: 1) > 0 && !state.offline)
                        if (state.canCounter) {
                            Text(stringResource(R.string.dp_rq_propose), style = BubuType.bodySm.copy(color = BubuColor.TextSecondary, fontSize = 16.sp), textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                state.suggestions.forEach { q -> Box(Modifier.weight(1f).heightIn(min = 52.dp).clip(RoundedCornerShape(12.dp)).background(BubuColor.Lavender).pressScale({ actions.onSuggest(q) }), contentAlignment = Alignment.Center) { Text(money(q), style = BubuType.label.copy(color = BubuColor.StageDeep, fontSize = 16.sp, fontWeight = FontWeight.Bold), maxLines = 1) } }
                                val other = stringResource(R.string.dp_rq_other)
                                Box(Modifier.weight(1f).heightIn(min = 52.dp).clip(RoundedCornerShape(12.dp)).background(BubuColor.Lavender).pressScale(actions.onCounter).semantics { contentDescription = other }, contentAlignment = Alignment.Center) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        BubuIcon("edit", size = 18.dp, tint = BubuColor.StageDeep)
                                        Text(other, style = BubuType.label.copy(color = BubuColor.StageDeep, fontWeight = FontWeight.Bold), maxLines = 1)
                                    }
                                }
                            }
                        }
                        DriverButton(stringResource(R.string.dp_close), actions.onBack, style = BubuButtonStyle.Glass)
                        Box(Modifier.fillMaxWidth().heightIn(min = 48.dp).pressScale(actions.onDecline), contentAlignment = Alignment.Center) { Text(stringResource(R.string.dp_rq_decline), style = BubuType.label.copy(color = BubuColor.StageDeep, fontSize = 16.sp, fontWeight = FontWeight.Bold)) }
                    } else {
                    // ONE obvious tap: Accept (big, blue). Refuse is the small grey pill. Blocked drivers get the same slot, but it leads to paying (never a dead end).
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        DriverButton(stringResource(R.string.gd_decline), actions.onDecline, Modifier.width(112.dp), style = BubuButtonStyle.Glass, enabled = state.phase != RequestPhase.SENDING)
                        DriverButton(
                            if (blocked) stringResource(R.string.gd_pay_now) else acceptText, if (blocked) actions.onPay else actions.onAccept, Modifier.weight(1f),
                            style = if (blocked) BubuButtonStyle.Burgundy else if (deliveryLike) BubuButtonStyle.Burgundy else BubuButtonStyle.Accent,
                            loading = state.phase == RequestPhase.SENDING, trailingIcon = "arrow_forward",
                            enabled = live && (state.secondsLeft ?: 1) > 0 && !state.offline,
                        )
                    }
                    if (state.canCounter && !blocked) DriverButton(stringResource(R.string.gd_propose_price), actions.onCounter, style = BubuButtonStyle.Ghost, enabled = state.phase == RequestPhase.NEW, compact = true)
                    }
                }
                RequestPhase.ACCEPTED -> DriverButton(stringResource(R.string.gd_req_continue), actions.onContinue, style = if (deliveryLike) BubuButtonStyle.Burgundy else BubuButtonStyle.Accent, trailingIcon = "arrow_forward")
                else -> DriverButton(stringResource(R.string.gd_back_to_requests), actions.onBack, style = BubuButtonStyle.Glass)
            }
        }
    )
}

/** 44 dp dark round control floating on the dark map (48 dp touch target). */
@Composable
internal fun DarkRoundButton(icon: String, onClick: () -> Unit, description: String, mirror: Boolean = false, dot: Boolean = false) {
    Box(
        Modifier.size(DriverTouchMin).clip(CircleShape).background(Color(0xEBFFFFFF)).border(1.dp, Color(0xFFE7E4DF), CircleShape).pressScale(onClick)
            .semantics { contentDescription = description; role = Role.Button },
        contentAlignment = Alignment.Center
    ) {
        BubuIcon(icon, size = 22.dp, tint = BubuColor.Navy, mirror = mirror)
        if (dot) Box(Modifier.align(Alignment.TopEnd).padding(top = 10.dp, end = 10.dp).size(9.dp).clip(CircleShape).background(BubuColor.BurgundySoft).border(2.dp, Color(0xFFFFFFFF), CircleShape))
    }
}

/** The 76 dp ring of the offer: the arc follows the remaining seconds from the state (a 1 s linear glide per tick). */
@Composable
private fun OfferRing(secondsLeft: Int, total: Int, color: Color) {
    val m = dz.kherja.app.ui.glass.motion.bubuMotion()
    val target = (secondsLeft.coerceAtLeast(0).toFloat() / total.coerceAtLeast(1)).coerceIn(0f, 1f)
    val f by androidx.compose.animation.core.animateFloatAsState(target, if (m.reduced) androidx.compose.animation.core.tween(0) else androidx.compose.animation.core.tween(1000, easing = androidx.compose.animation.core.LinearEasing), label = "offerRing")
    val tone = if (secondsLeft <= 20) BubuColor.Danger else color
    val desc = stringResource(R.string.dv_time_left) + " " + clockText(secondsLeft)
    Box(Modifier.size(76.dp).semantics { contentDescription = desc }, contentAlignment = Alignment.Center) {
        androidx.compose.foundation.Canvas(Modifier.size(76.dp)) {
            val w = 7.dp.toPx(); val inset = w / 2
            val arc = androidx.compose.ui.geometry.Size(size.width - w, size.height - w)
            drawArc(Color(0xFFE7E4DF), 0f, 360f, false, topLeft = androidx.compose.ui.geometry.Offset(inset, inset), size = arc, style = androidx.compose.ui.graphics.drawscope.Stroke(w))
            drawArc(tone, -90f, 360f * f, false, topLeft = androidx.compose.ui.geometry.Offset(inset, inset), size = arc, style = androidx.compose.ui.graphics.drawscope.Stroke(w, cap = androidx.compose.ui.graphics.StrokeCap.Round))
        }
        Text(clockText(secondsLeft), style = BubuType.heading.copy(color = BubuColor.Navy, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold), maxLines = 1)
    }
}

@Composable
private fun InfoPill(icon: String, text: String, modifier: Modifier, violet: Boolean = false) {
    val fg = if (violet) BubuColor.OnLightBurgundy else BubuColor.Navy
    Row(
        modifier.heightIn(min = 50.dp).clip(RoundedCornerShape(18.dp)).background(if (violet) Color(0xFFF3F1EC) else BubuColor.SurfaceLow).padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)
    ) {
        BubuIcon(icon, size = 18.dp, tint = if (violet) BubuColor.Burgundy else BubuColor.Blue)
        Text(text, style = BubuType.label.copy(color = fg, fontWeight = FontWeight.Bold), maxLines = 2, textAlign = TextAlign.Center, modifier = Modifier.weight(1f, fill = false))
    }
}

/** Dotted route (blue start dot, dotted line, navy square) with the pickup note and the passenger on the right. */
@Composable
private fun OfferRoute(from: String, to: String, pickupNote: String?, who: String?, sub: String?) {
    val dash = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(2f, 12f))
    Row(Modifier.fillMaxWidth().heightIn(min = 78.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        androidx.compose.foundation.Canvas(Modifier.width(16.dp).fillMaxHeight()) {
            val cx = size.width / 2
            drawCircle(BubuColor.Blue, 5.5.dp.toPx(), androidx.compose.ui.geometry.Offset(cx, 9.dp.toPx()))
            drawLine(Color(0xFF80868C), androidx.compose.ui.geometry.Offset(cx, 20.dp.toPx()), androidx.compose.ui.geometry.Offset(cx, size.height - 20.dp.toPx()), 2.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round, pathEffect = dash)
            drawRoundRect(BubuColor.Navy, androidx.compose.ui.geometry.Offset(cx - 5.5.dp.toPx(), size.height - 17.dp.toPx()), androidx.compose.ui.geometry.Size(11.dp.toPx(), 11.dp.toPx()), androidx.compose.ui.geometry.CornerRadius(3.dp.toPx()))
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.SpaceBetween) {
            Column {
                Text(from, style = BubuType.bodyLg.copy(fontWeight = FontWeight.Bold, color = BubuColor.Navy), maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (pickupNote != null) Text(pickupNote, style = BubuType.bodySm.copy(color = BubuColor.TextSecondary, fontSize = 12.5.sp), maxLines = 2)
            }
            Text(to, style = BubuType.bodyLg.copy(fontWeight = FontWeight.Bold, color = BubuColor.Navy), maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 10.dp))
        }
        if (who != null || sub != null) Column(Modifier.widthIn(max = 120.dp), horizontalAlignment = Alignment.End) {
            if (who != null) Text(who, style = BubuType.label.copy(color = BubuColor.Navy, fontWeight = FontWeight.Bold), maxLines = 2, textAlign = TextAlign.End)
            if (sub != null) Text(sub, style = BubuType.bodySm.copy(color = BubuColor.TextSecondary), maxLines = 2, textAlign = TextAlign.End)
        }
    }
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
    /** Real server data for the board "Demandes" card; null = not known, nothing drawn. */
    val riderName: String? = null, val riderRating: String? = null,
    val pickupKm: Double? = null, val pickupEtaMin: Int? = null, val tripKm: Double? = null,
    /** Rides the driver can counter (opens the counter-offer). */
    val canCounter: Boolean = false,
)

enum class QueueSort { CLOSEST, BEST_PRICE, SHORTEST }

/** Client-side sort of the real queue. Unknown values sort last; ties keep server order. */
fun sortQueue(rows: List<DriverQueueRow>, sort: QueueSort): List<DriverQueueRow> = when (sort) {
    QueueSort.CLOSEST -> rows.sortedBy { it.pickupKm ?: Double.MAX_VALUE }
    QueueSort.BEST_PRICE -> rows.sortedByDescending { it.priceDzd }
    QueueSort.SHORTEST -> rows.sortedBy { it.tripKm ?: Double.MAX_VALUE }
}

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
    val onCounter: (DriverQueueRow) -> Unit = {},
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
                if (state.commissionBlockedDzd != null) BlockedBanner(state.commissionBlockedDzd, actions.onPay)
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
            else -> BoardQueueList(state, actions, bottomInset)
        } }
    }
}

/** Board "Chauffeur · Demandes": count + pulsing online dot, sort chips, one card per real request. */
@Composable
private fun BoardQueueList(state: DriverQueueState, actions: DriverQueueActions, bottomInset: androidx.compose.ui.unit.Dp) {
    var sort by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(QueueSort.CLOSEST) }
    val dismissed = androidx.compose.runtime.saveable.rememberSaveable(saver = androidx.compose.runtime.saveable.listSaver<androidx.compose.runtime.snapshots.SnapshotStateList<String>, String>({ it.toList() }, { it.toMutableStateList() })) { androidx.compose.runtime.mutableStateListOf() }
    val visible = sortQueue(state.rows.filter { it.id !in dismissed && (it.secondsLeft == null || it.secondsLeft > 0) }, sort)
    val withKm = state.rows.filter { it.pickupKm != null }
    val closestId = if (withKm.size >= 2) withKm.minByOrNull { it.pickupKm!! }?.id else null
    val bestId = if (state.rows.size >= 2) state.rows.maxByOrNull { it.priceDzd }?.id else null
    val m = dz.kherja.app.ui.glass.motion.bubuMotion()
    LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp), contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = bottomInset + dz.kherja.app.ui.glass.bubuSystemBottom(0.dp))) {
        item(key = "_head") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.vq_nearby, visible.size), style = BubuType.bodySm.copy(color = BubuColor.TextSecondary), modifier = Modifier.weight(1f), maxLines = 2)
                    OnlineDot(state.online)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(QueueSort.CLOSEST to R.string.vq_sort_closest, QueueSort.BEST_PRICE to R.string.vq_sort_best, QueueSort.SHORTEST to R.string.vq_sort_shortest).forEach { (k, res) ->
                        val on = sort == k
                        Box(Modifier.heightIn(min = 48.dp).clip(RoundedCornerShape(24.dp)).background(if (on) BubuColor.Lime else Color.White)
                            .border(1.dp, if (on) BubuColor.Lime else BubuColor.Hairline, RoundedCornerShape(24.dp))
                            .pressScale({ sort = k }).semantics { role = Role.Tab; selected = on }.padding(horizontal = 14.dp, vertical = 8.dp), contentAlignment = Alignment.Center) {
                            Text(stringResource(res), style = BubuType.labelSm.copy(color = if (on) BubuColor.Ink else BubuColor.TextSecondary, fontSize = 16.sp, fontWeight = FontWeight.SemiBold), maxLines = 1)
                        }
                    }
                }
            }
        }
        itemsIndexed(visible, key = { _, r -> r.id }) { i, r ->
            Box(Modifier.animateItem(fadeInSpec = m.fadeInSpec(), placementSpec = m.placementSpec(), fadeOutSpec = m.fadeOutSpec())) {
                BubuEnterItem(i) {
                    BoardQueueCard(r, first = i == 0, closest = r.id == closestId, best = r.id == bestId, accepting = state.acceptingId == r.id,
                        onAccept = { actions.onAccept(r) }, onCounter = { actions.onCounter(r) }, onDismiss = { dismissed.add(r.id) }, onClick = { actions.onOpen(r) })
                }
            }
        }
    }
}

@Composable
private fun bubuMotionStill() = dz.kherja.app.ui.glass.motion.bubuMotion().reduced || androidx.compose.ui.platform.LocalInspectionMode.current

@Composable
private fun BoardQueueCard(r: DriverQueueRow, first: Boolean, closest: Boolean, best: Boolean, accepting: Boolean, onAccept: () -> Unit, onCounter: () -> Unit, onDismiss: () -> Unit, onClick: () -> Unit) {
    val lang = java.util.Locale.getDefault().language
    val shape = RoundedCornerShape(22.dp)
    val surface = if (first) Modifier.whiteGlass(shape).background(Color.White.copy(alpha = 0.5f)).border(2.dp, BubuColor.Navy, shape)
        else Modifier.bubuShadow(y = 8.dp, blur = 22.dp, shape = shape, color = BubuColor.ShadowNavy, alpha = 0.08f).clip(shape).background(Color.White)
    // New request: slides in from the top (spring.pop) and its border flashes lime for 400 ms. Reduced motion: nothing moves.
    val still = bubuMotionStill()
    val flash = androidx.compose.runtime.remember { androidx.compose.animation.core.Animatable(if (still) 0f else 1f) }
    val slide = androidx.compose.runtime.remember { androidx.compose.animation.core.Animatable(if (still) 0f else 1f) }
    androidx.compose.runtime.LaunchedEffect(r.id) { if (!still) { launch { slide.animateTo(0f, dz.kherja.app.ui.glass.motion.StageMotion.pop()) }; flash.animateTo(0f, androidx.compose.animation.core.tween(400)) } }
    Column(Modifier.fillMaxWidth().graphicsLayer { translationY = -40.dp.toPx() * slide.value; alpha = 1f - 0.6f * slide.value }.then(surface).border(2.dp, BubuColor.Lime.copy(alpha = flash.value), shape).pressScale(onClick).padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (r.riderName != null) NBAvatar(r.riderName, 36.dp)
            Column(Modifier.weight(1f)) {
                r.riderRating?.let { Text("★ $it", style = BubuType.label.copy(fontSize = 13.sp), maxLines = 1) }
                val away = listOfNotNull(r.pickupKm?.let { BubuFormat.distanceKm(it, lang) }, r.pickupEtaMin?.let { "$it min" }).joinToString(" · ")
                if (away.isNotEmpty()) Text(stringResource(R.string.vq_away, away), style = BubuType.caption.copy(color = BubuColor.TextSecondary), maxLines = 1)
                else if (r.meta.isNotBlank()) Text(r.meta, style = BubuType.caption.copy(color = BubuColor.TextSecondary), maxLines = 1)
            }
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(money(r.priceDzd), style = BubuType.priceSm.copy(color = BubuColor.Navy, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold), maxLines = 1)
                if (closest) LimeBadge(stringResource(R.string.vq_sort_closest)) else if (best) LimeBadge(stringResource(R.string.vq_sort_best))
                r.badge?.let { StatusBadge(it, BubuStatus.Info) }
            }
        }
        Text(
            "${r.from} → ${r.to}" + (r.tripKm?.let { " · " + BubuFormat.distanceKm(it, lang) } ?: ""),
            style = BubuType.label.copy(fontSize = 13.sp), maxLines = 2, overflow = TextOverflow.Ellipsis,
        )
        if (r.womenOnly) WomenBadge()
        r.secondsLeft?.let { sec ->
            val f by androidx.compose.animation.core.animateFloatAsState((sec.toFloat() / REQUEST_WINDOW_S).coerceIn(0f, 1f), androidx.compose.animation.core.tween(1000, easing = androidx.compose.animation.core.LinearEasing), label = "expiry")
            Box(Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(3.dp)).background(BubuColor.Hairline).semantics { contentDescription = "" }) {
                Box(Modifier.fillMaxWidth(f).fillMaxHeight().clip(RoundedCornerShape(3.dp)).background(androidx.compose.ui.graphics.Brush.horizontalGradient(listOf(Color(0xFF2B3137), BubuColor.Navy))))
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (r.canAccept) DriverButton(stringResource(R.string.dv_accept_short), onAccept, Modifier.weight(1f), style = BubuButtonStyle.Lime, loading = accepting, compact = true)
            else DriverButton(stringResource(R.string.gd_open), onClick, Modifier.weight(1f), compact = true)
            if (r.canCounter) Box(Modifier.heightIn(min = 48.dp).clip(RoundedCornerShape(24.dp)).background(Color.White).border(1.dp, BubuColor.Hairline, RoundedCornerShape(24.dp))
                .pressScale(onCounter).padding(horizontal = 14.dp), contentAlignment = Alignment.Center) {
                Text(stringResource(R.string.vq_propose), style = BubuType.label.copy(color = BubuColor.Navy, fontSize = 13.sp), maxLines = 1)
            }
            val dis = stringResource(R.string.vq_dismiss)
            Box(Modifier.size(48.dp).clip(CircleShape).background(Color.White).border(1.dp, BubuColor.Hairline, CircleShape).pressScale(onDismiss).semantics { contentDescription = dis }, contentAlignment = Alignment.Center) {
                BubuIcon("close", size = 18.dp, tint = BubuColor.TextSecondary)
            }
        }
    }
}

@Suppress("unused")
@Composable
private fun LegacyQueueRow(r: DriverQueueRow, accepting: Boolean = false, onAccept: () -> Unit = {}, onClick: () -> Unit) {
    QueueRow(r, accepting, onAccept, onClick)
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
    GlassCard(Modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp), onClick = onClick, contentPadding = 16.dp) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(Modifier.size(46.dp).clip(RoundedCornerShape(15.dp)).background(bg), contentAlignment = Alignment.Center) { BubuIcon(icon, size = 22.dp, tint = fg) }
                Column(Modifier.weight(1f)) {
                    Text(r.from, style = BubuType.label, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text("→ " + r.to, style = BubuType.body.copy(color = BubuColor.TextSecondary), maxLines = 2, overflow = TextOverflow.Ellipsis)
                    if (r.meta.isNotBlank()) Text(r.meta, style = BubuType.bodySm.copy(color = BubuColor.TextSecondary), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (r.womenOnly) WomenBadge(Modifier.padding(top = 6.dp))
                }
                Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(money(r.priceDzd), style = BubuType.priceSm.copy(color = if (food) BubuColor.Burgundy else BubuColor.Navy, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold), maxLines = 1)
                    r.badge?.let { StatusBadge(it, BubuStatus.Info) }
                }
            }
            if (r.canAccept || r.secondsLeft != null) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                r.secondsLeft?.let { sec -> Text(stringResource(R.string.dv_expires_in, clockText(sec)), style = BubuType.bodySm.copy(color = countdownTone(sec)), modifier = Modifier.weight(1f), maxLines = 2) }
                    ?: Box(Modifier.weight(1f))
                if (r.canAccept) DriverButton(stringResource(R.string.dv_accept_short), onAccept, Modifier.weight(1f), style = if (food) BubuButtonStyle.Burgundy else BubuButtonStyle.Primary, loading = accepting, compact = true, trailingIcon = "arrow_forward")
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
        // board "Contre-offre": small-caps label, glass pill stepper (orb − · violet price · orb +), quick chips, final-choice note
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Text(stringResource(R.string.gd_your_counter).uppercase(), style = BubuType.labelSm.copy(color = BubuColor.TextSecondary, letterSpacing = 0.5.sp), modifier = Modifier.fillMaxWidth())
                Row(Modifier.fillMaxWidth().whiteGlass(RoundedCornerShape(30.dp)).padding(8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                    RoundStep("remove", false, actions.onMinus, state.myFareDzd > state.minDzd, stringResource(R.string.gd_decrease))
                    Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(BubuFormat.number(state.myFareDzd.toLong(), bubuLang()), style = BubuType.displayLg.copy(color = BubuColor.Navy, fontSize = 32.sp, fontWeight = FontWeight.ExtraBold), maxLines = 1)
                        Text(BubuFormat.currency(bubuLang()), style = BubuType.section.copy(color = BubuColor.Navy), modifier = Modifier.padding(bottom = 5.dp))
                    }
                    RoundStep("add", true, actions.onPlus, state.myFareDzd < state.maxDzd, stringResource(R.string.gd_increase))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), modifier = Modifier.fillMaxWidth()) {
                    state.quick.forEach { q ->
                        Box(
                            Modifier.heightIn(min = DriverTouchMin).clip(RoundedCornerShape(20.dp)).background(Color.White).border(1.dp, BubuColor.Hairline, RoundedCornerShape(20.dp))
                                .pressScale({ actions.onQuick(q) }).semantics { role = Role.Button }.padding(horizontal = 14.dp),
                            contentAlignment = Alignment.Center
                        ) { Text(money(q), style = BubuType.labelMd.copy(color = BubuColor.TextSecondary, fontWeight = FontWeight.SemiBold), maxLines = 1) }
                    }
                }
                Text(stringResource(R.string.dv_accept_note), style = BubuType.bodySm.copy(color = BubuColor.TextSecondary, fontSize = 13.sp), textAlign = TextAlign.Center)
                if (state.errorText != null) BubuInlineError(state.errorText)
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
    @Suppress("UNUSED_VARIABLE") val unused = primary
    Box(
        Modifier.size(DriverTouchMin).semantics { contentDescription = description; role = Role.Button }.alpha(if (enabled) 1f else 0.45f).pressScale({ if (enabled) onClick() }),
        contentAlignment = Alignment.Center
    ) { BubuOrb(icon, 40.dp) }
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

/**
 * Why the queue is empty. A prepaid balance that is too low carries no amount and is not an overdue
 * bill: saying "Weekly commission overdue: 0 DZD" was both wrong and a number this product does not
 * print. A real overdue settlement (the legacy weekly model) keeps its own wording.
 */
@Composable
private fun BlockedBanner(amountDzd: Double?, onPay: () -> Unit) {
    val overdue = (amountDzd ?: 0.0) > 0.005
    BubuNoticeBanner(
        if (overdue) stringResource(R.string.gd_blocked_banner, money(amountDzd ?: 0.0)) else stringResource(R.string.dp_blocked_wallet_banner),
        BubuStatus.Danger, icon = "warning",
        actionText = stringResource(if (overdue) R.string.gd_pay_now else R.string.dp_top_up), onAction = onPay,
    )
}
