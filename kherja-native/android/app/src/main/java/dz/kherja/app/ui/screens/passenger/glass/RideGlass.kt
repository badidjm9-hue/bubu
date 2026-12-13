@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package dz.kherja.app.ui.screens.passenger.glass

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dz.kherja.app.R
import dz.kherja.app.data.model.VehicleType
import dz.kherja.app.ui.glass.BubuButton
import dz.kherja.app.ui.glass.BubuButtonStyle
import dz.kherja.app.ui.glass.BubuColor
import dz.kherja.app.ui.glass.BubuConfetti
import dz.kherja.app.ui.glass.BubuDivider
import dz.kherja.app.ui.glass.BubuFormat
import dz.kherja.app.ui.glass.BubuIcon
import dz.kherja.app.ui.glass.BubuInfoRow
import dz.kherja.app.ui.glass.BubuInlineError
import dz.kherja.app.ui.glass.BubuNoticeBanner
import dz.kherja.app.ui.glass.BubuPage
import dz.kherja.app.ui.glass.BubuRadius
import dz.kherja.app.ui.glass.BubuStatus
import dz.kherja.app.ui.glass.BubuStepper
import dz.kherja.app.ui.glass.BubuTextButton
import dz.kherja.app.ui.glass.BubuTextField
import dz.kherja.app.ui.glass.BubuType
import dz.kherja.app.ui.glass.ErrorState
import dz.kherja.app.ui.glass.FareStepper
import dz.kherja.app.ui.glass.GlassCard
import dz.kherja.app.ui.glass.NBAvatar
import dz.kherja.app.ui.glass.NBBlue
import dz.kherja.app.ui.glass.NBCancelPill
import dz.kherja.app.ui.glass.NBDanger
import dz.kherja.app.ui.glass.NBDarkMap
import dz.kherja.app.ui.glass.NBFieldBorder
import dz.kherja.app.ui.glass.NBMuted
import dz.kherja.app.ui.glass.NBPage
import dz.kherja.app.ui.glass.NBPanel
import dz.kherja.app.ui.glass.NBPanelBorder
import dz.kherja.app.ui.glass.NBPanelHigh
import dz.kherja.app.ui.glass.NBPopStars
import dz.kherja.app.ui.glass.NBRadar
import dz.kherja.app.ui.glass.NBStagger
import dz.kherja.app.ui.glass.motion.drawTrimmedPath
import dz.kherja.app.ui.glass.NBRoundButton
import dz.kherja.app.ui.glass.NBRouteGlyph
import dz.kherja.app.ui.glass.NBSearchBar
import dz.kherja.app.ui.glass.NBSheet
import dz.kherja.app.ui.glass.NBSky
import dz.kherja.app.ui.glass.SectionHeader
import dz.kherja.app.ui.glass.SkeletonCard
import dz.kherja.app.ui.glass.StatusBadge
import dz.kherja.app.ui.glass.Text
import dz.kherja.app.ui.glass.bubuDeblur
import dz.kherja.app.ui.glass.bubuLang
import dz.kherja.app.ui.glass.bubuShadow
import dz.kherja.app.ui.glass.money
import dz.kherja.app.ui.glass.motion.AnimatedAmount
import dz.kherja.app.ui.glass.motion.bubuMotion
import dz.kherja.app.ui.glass.nbLightBrush
import dz.kherja.app.ui.glass.NBInkMuted
import dz.kherja.app.ui.glass.NBMap
import dz.kherja.app.ui.glass.nbStill
import dz.kherja.app.ui.glass.pressScale
import dz.kherja.app.ui.glass.rememberCountUp

// ============================================================================ shared small pieces
@Composable
fun OfflineStrip(offline: Boolean, modifier: Modifier = Modifier) {
    if (offline) BubuNoticeBanner(stringResource(R.string.gp_offline_banner), BubuStatus.Warning, modifier, icon = "offline")
}

@Composable
fun vehicleLabel(type: VehicleType): String =
    stringResource(if (type == VehicleType.CAR) R.string.gp_vehicle_car else R.string.gp_vehicle_moto)

fun vehicleIllustration(type: VehicleType): String = if (type == VehicleType.CAR) "photo_tile_car" else "photo_tile_scooter"

/** A selectable place row (saved address, popular place or recent). */
data class PlaceItem(val id: String, val title: String, val address: String, val icon: String = "map_pin")

// ============================================================================ shared ride types (the request screens live in RideRequestGlass.kt)
enum class LocationKind { PICKUP, DESTINATION }

data class RouteSummary(val pickup: String, val dropoff: String, val distanceKm: Double? = null, val durationMin: Int? = null)

// ============================================================================ P21 / P22 / P23 — searching + multi-driver offers (Search.dc: dark radar + white sheet)
enum class SearchPhase { SEARCHING, OFFERS, PENDING_SYNC, SYNC_FAILED, NO_DRIVER, ACCEPTING }

/**
 * One driver's negotiation thread. A passenger can hold SEVERAL of these at once and answer each independently.
 * [lastActor] = who made the current price ("driver" | "passenger"); [status] = pending | accepted | rejected | expired | withdrawn.
 */
data class OfferItem(
    val id: String, val priceDzd: Double, val isCounter: Boolean,
    val driverName: String? = null, val rating: Double? = null, val vehicle: String? = null,
    val lastActor: String = "driver", val status: String = "pending", val expiresInSeconds: Int? = null, val busy: Boolean = false, val etaMinutes: Int? = null,
)

data class RideSearchUiState(
    val phase: SearchPhase = SearchPhase.SEARCHING, val route: RouteSummary, val vehicle: VehicleType = VehicleType.CAR,
    val proposedDzd: Double = 0.0, val offers: List<OfferItem> = emptyList(), val offline: Boolean = false, val messageKey: String? = null,
    val estimateDzd: Double? = null, val counterFor: OfferItem? = null, val counterDzd: Double = 0.0,
    /** The request asked for a woman driver: badge on the request and on the offers list. */
    val womenPreferred: Boolean = false,
    /** The server refused the women-driver option (live or on replay from the outbox): say that instead of the generic failure. */
    val womenRefused: Boolean = false,
)
data class RideSearchActions(
    val onBack: () -> Unit = {}, val onCancel: () -> Unit = {}, val onOpenOffer: (OfferItem) -> Unit = {}, val onAccept: (OfferItem) -> Unit = {},
    val onDecline: (OfferItem) -> Unit = {}, val onRaise: () -> Unit = {}, val onRetry: () -> Unit = {},
    val onCounter: (OfferItem) -> Unit = {}, val onCounterMinus: () -> Unit = {}, val onCounterPlus: () -> Unit = {}, val onCounterSend: () -> Unit = {}, val onCounterDismiss: () -> Unit = {},
)

/** mm:ss countdown text for an offer expiry. */
fun offerCountdown(seconds: Int): String = "%d:%02d".format(seconds.coerceAtLeast(0) / 60, seconds.coerceAtLeast(0) % 60)

@Composable
fun RideSearchContent(state: RideSearchUiState, actions: RideSearchActions) {
    val failed = state.phase == SearchPhase.SYNC_FAILED || state.phase == SearchPhase.NO_DRIVER
    val hasOffers = state.phase == SearchPhase.OFFERS || state.phase == SearchPhase.ACCEPTING
    BoxWithConstraints(Modifier.fillMaxSize().background(nbLightBrush())) {
        NBRadar(Modifier.fillMaxWidth().height(maxHeight * 0.56f), active = state.phase == SearchPhase.SEARCHING || hasOffers)
        Box(Modifier.statusBarsPadding().padding(start = 20.dp, top = 12.dp)) {
            NBRoundButton("arrow_back", stringResource(R.string.gp_back), actions.onBack, bg = Color.White, tint = BubuColor.Navy, border = NBFieldBorder, shadow = true)
        }
        NBSheet(Modifier.align(Alignment.BottomCenter).heightIn(min = maxHeight * 0.46f, max = maxHeight * 0.70f)) {
            Column(
                Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(horizontal = 18.dp).padding(top = 14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OfflineStrip(state.offline)
                when (state.phase) {
                    SearchPhase.SYNC_FAILED -> ErrorState(stringResource(R.string.gp_request_failed), body = stringResource(if (state.womenRefused) R.string.wd_not_allowed else R.string.gp_request_failed_body), retryText = stringResource(R.string.gp_retry), onRetry = actions.onRetry)
                    SearchPhase.NO_DRIVER -> ErrorState(stringResource(R.string.gp_no_driver), body = stringResource(R.string.gp_no_driver_body), retryText = stringResource(R.string.gp_try_again), onRetry = actions.onRetry)
                    else -> {
                        NBStagger(0) { SearchHeader(state, hasOffers) }
                        if (!hasOffers) NBSearchBar(Modifier.padding(top = 2.dp))
                        if (state.womenPreferred) WomenBadge(offers = hasOffers)
                        if (hasOffers) {
                            SlideUpOnEnter {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    // Each driver's card enters on arrival (reference `enter`, once per offer id).
                                    state.offers.forEachIndexed { i, o -> androidx.compose.runtime.key(o.id) { AuthEnter(i) { OfferCard(o, state.proposedDzd, state.phase == SearchPhase.ACCEPTING, actions) } } }
                                }
                            }
                        } else {
                            Row(
                                Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(NBPage).padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Text(state.route.pickup, style = BubuType.label.copy(fontWeight = FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                BubuIcon("arrow_forward", size = 18.dp, tint = BubuColor.TextSecondary, mirror = true)
                                Text(state.route.dropoff, style = BubuType.label.copy(fontWeight = FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                            }
                        }
                        if (state.messageKey != null) BubuInlineError(stringResource(R.string.error_generic))
                    }
                }
                Spacer(Modifier.height(2.dp))
            }
            Box(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 18.dp).padding(top = 10.dp, bottom = 16.dp)) {
                NBCancelPill(stringResource(R.string.gp_cancel_ride), actions.onCancel)
            }
        }
    }
    val cf = state.counterFor
    if (cf != null) dz.kherja.app.ui.glass.BubuBottomSheet(actions.onCounterDismiss) { CounterSheetBody(cf, state, actions) }
}

/** "Looking for a driver..." with the pulsing blue dot, and under it how many offers came and what you proposed. */
@Composable
private fun SearchHeader(state: RideSearchUiState, hasOffers: Boolean) {
    val still = nbStill()
    val pulse = if (still) 1f else {
        val t = rememberInfiniteTransition(label = "dot")
        val v by t.animateFloat(1f, 1.35f, infiniteRepeatable(tween(900), RepeatMode.Reverse), label = "p"); v
    }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(Modifier.size(24.dp), contentAlignment = Alignment.Center) {
            Box(Modifier.size(24.dp).graphicsLayer { scaleX = pulse; scaleY = pulse }.clip(CircleShape).background(NBBlue.copy(alpha = 0.18f)))
            Box(Modifier.size(12.dp).clip(CircleShape).background(NBBlue))
        }
        Column(Modifier.weight(1f)) {
            Text(
                stringResource(when (state.phase) { SearchPhase.PENDING_SYNC -> R.string.gp_search_pending; SearchPhase.OFFERS, SearchPhase.ACCEPTING -> R.string.gp_search_offers; else -> R.string.gp_search_looking }),
                style = BubuType.heading.copy(fontSize = 20.sp, fontWeight = FontWeight.ExtraBold),
            )
            val sub = when {
                state.phase == SearchPhase.PENDING_SYNC -> stringResource(R.string.gp_search_pending_body)
                hasOffers && state.offers.isNotEmpty() -> pluralStringResource(R.plurals.gs_driver_offers, state.offers.size, state.offers.size) + " · " + stringResource(R.string.gp_your_offer) + " " + money(state.proposedDzd)
                else -> stringResource(R.string.gp_your_offer) + " " + money(state.proposedDzd)
            }
            Text(sub, style = BubuType.bodySm.copy(fontSize = 13.sp))
        }
    }
}

/** Body of the per-driver counter sheet (kept separate so it can be rendered without a Dialog window in screenshots). */
@Composable
fun CounterSheetBody(cf: OfferItem, state: RideSearchUiState, actions: RideSearchActions) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text(stringResource(R.string.gs_counter_sheet_title, cf.driverName ?: stringResource(R.string.gp_driver)), style = BubuType.heading)
        Text(stringResource(R.string.gs_counter_sheet_sub, money(cf.priceDzd)), style = BubuType.body.copy(color = BubuColor.TextSecondary))
        BubuStepper(
            money(state.counterDzd), actions.onCounterMinus, actions.onCounterPlus,
            canMinus = FareStepper.canDecrease(state.counterDzd, state.proposedDzd), canPlus = FareStepper.canIncrease(state.counterDzd, state.proposedDzd),
            minusDescription = stringResource(R.string.gp_fare_decrease), plusDescription = stringResource(R.string.gp_fare_increase),
        )
        BubuButton(stringResource(R.string.gs_counter_send, money(state.counterDzd)), actions.onCounterSend, loading = cf.busy, trailingIcon = "arrow_forward")
    }
}

/**
 * One driver's offer card: avatar initials, name, rating / ETA / car, the price (it rolls when a counter arrives) and ONE big blue Accept.
 * "Suggest another price" and "No thanks" are quiet secondary links. Nothing here is invented: name, rating, vehicle, price
 * and expiry all come from the negotiation thread.
 */
@Composable
fun OfferCard(o: OfferItem, proposed: Double, busy: Boolean, actions: RideSearchActions) {
    val waitingForDriver = o.lastActor == "passenger"
    val open = o.status == "pending" && !busy && !o.busy
    val motion = bubuMotion()
    // Closed / expired / rejected threads dim (state token) and their actions collapse (surface-exit).
    val dim by androidx.compose.animation.core.animateFloatAsState(if (o.status == "pending" || o.status == "accepted") 1f else 0.6f, motion.state(), label = "offerDim")
    val name = o.driverName ?: stringResource(R.string.gp_driver)
    val shape = RoundedCornerShape(22.dp)
    Column(Modifier.fillMaxWidth().graphicsLayer { alpha = dim }.clip(shape).background(Color.White).border(1.5.dp, Color(0xFFE0E6F2), shape).padding(horizontal = 14.dp, vertical = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            NBAvatar(name, 44.dp, gradient = false)
            Column(Modifier.weight(1f)) {
                Text(name, style = BubuType.bodyLg.copy(fontSize = 16.sp, fontWeight = FontWeight.ExtraBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (o.rating != null && o.rating > 0) { BubuIcon("star", size = 14.dp, tint = BubuColor.Star, filled = true); Text(o.rating.toString().take(3), style = BubuType.bodySm.copy(fontSize = 13.sp)) }
                    val rest = listOfNotNull(o.etaMinutes?.let { stringResource(R.string.gp_minutes_short, it) }, o.vehicle).joinToString(" · ")
                    if (rest.isNotEmpty()) Text((if (o.rating != null && o.rating > 0) "· " else "") + rest, style = BubuType.bodySm.copy(fontSize = 13.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            // Price changes (counter-offers) roll like an odometer.
            AnimatedAmount(o.priceDzd, money(o.priceDzd), BubuType.price.copy(fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, color = BubuColor.Navy))
        }
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            dz.kherja.app.ui.glass.motion.BubuStateContent(o.status to waitingForDriver, label = "offerStatus") { _ -> when (o.status) {
                "accepted" -> StatusBadge(stringResource(R.string.gs_offer_status_accepted), BubuStatus.Success)
                "rejected" -> StatusBadge(stringResource(R.string.gs_offer_status_rejected), BubuStatus.Danger)
                "expired" -> StatusBadge(stringResource(R.string.gs_offer_status_expired), BubuStatus.Neutral)
                "withdrawn" -> StatusBadge(stringResource(R.string.gs_offer_status_withdrawn), BubuStatus.Neutral)
                "closed_other" -> StatusBadge(stringResource(R.string.gs_offer_status_closed_other), BubuStatus.Neutral)
                else -> {
                    val diff = o.priceDzd - proposed
                    StatusBadge(
                        when {
                            waitingForDriver -> stringResource(R.string.gs_offer_waiting_driver)
                            diff == 0.0 -> stringResource(R.string.rq_offer_same)
                            diff > 0 -> stringResource(R.string.rq_offer_more, money(diff))
                            else -> stringResource(R.string.rq_offer_less, money(-diff))
                        },
                        when { waitingForDriver -> BubuStatus.Warning; diff <= 0.0 -> BubuStatus.Success; else -> BubuStatus.Info }
                    )
                }
            } }
            if (o.expiresInSeconds != null && o.status == "pending") Text(stringResource(R.string.gs_offer_expires, offerCountdown(o.expiresInSeconds)), style = BubuType.caption)
        }
        androidx.compose.animation.AnimatedVisibility(o.status == "pending", enter = motion.expandEnter(), exit = motion.collapseExit()) {
            Column {
                Spacer(Modifier.height(10.dp))
                // ONE obvious action. While the driver still has to answer our counter, the card says so instead of showing a dead button.
                if (!waitingForDriver) BubuButton(stringResource(R.string.rq_accept_for, money(o.priceDzd)), { actions.onAccept(o) }, style = BubuButtonStyle.Accent, height = 48.dp, enabled = open, loading = busy || o.busy)
                else Text(stringResource(R.string.rq_offer_wait_note), style = BubuType.bodySm, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                Row(Modifier.fillMaxWidth().padding(top = 2.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                    if (!waitingForDriver) BubuTextButton(stringResource(R.string.rq_offer_other_price), { if (open) actions.onCounter(o) }, Modifier.defaultMinSize(minHeight = 48.dp))
                    BubuTextButton(stringResource(R.string.rq_offer_no_thanks), { if (open) actions.onDecline(o) }, Modifier.defaultMinSize(minHeight = 48.dp), color = BubuColor.TextSecondary)
                }
            }
        }
    }
}

// P23 — response screen for one offer
data class CounterOfferUiState(val offer: OfferItem, val proposedDzd: Double, val route: RouteSummary, val busy: Boolean = false, val error: Boolean = false)
data class CounterOfferActions(val onBack: () -> Unit = {}, val onAccept: () -> Unit = {}, val onDecline: () -> Unit = {})

@Composable
fun CounterOfferResponseContent(state: CounterOfferUiState, actions: CounterOfferActions) {
    BubuPage(
        stringResource(R.string.gp_counter_title), onBack = actions.onBack, backDescription = stringResource(R.string.gp_back),
        footer = {
            BubuButton(stringResource(R.string.gp_accept_fare, money(state.offer.priceDzd)), actions.onAccept, loading = state.busy, height = 60.dp, trailingIcon = "arrow_forward")
            NBCancelPill(stringResource(R.string.gp_decline), actions.onDecline, enabled = !state.busy)
        }
    ) {
        GlassCard(Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                NBAvatar(state.offer.driverName ?: stringResource(R.string.gp_driver), 56.dp, gradient = false)
                Column {
                    Text(state.offer.driverName ?: stringResource(R.string.gp_driver_proposes), style = BubuType.bodySm)
                    Text(money(state.offer.priceDzd), style = BubuType.price.copy(fontWeight = FontWeight.ExtraBold))
                }
            }
            BubuDivider(Modifier.padding(vertical = 10.dp))
            BubuInfoRow(stringResource(R.string.gp_your_offer), money(state.proposedDzd))
            val diff = state.offer.priceDzd - state.proposedDzd
            BubuInfoRow(stringResource(R.string.gp_difference), (if (diff > 0) "+" else "") + money(diff), valueColor = if (diff > 0) BubuColor.Danger else BubuColor.Success)
        }
        GlassCard(Modifier.fillMaxWidth()) { RouteLines(state.route.pickup, state.route.dropoff) }
        Text(stringResource(R.string.gp_counter_note), style = BubuType.caption)
        if (state.error) BubuInlineError(stringResource(R.string.error_generic))
    }
}

/** Blue dot, dotted line, navy dot: pickup above destination, as plain lines of text. */
@Composable
private fun RouteLines(pickup: String, dropoff: String) {
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(Modifier.fillMaxHeight().width(14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.padding(top = 5.dp).size(12.dp).clip(CircleShape).background(NBBlue))
            Box(Modifier.weight(1f).width(2.dp).background(Color(0xFF9AA8C4)))
            Box(Modifier.padding(bottom = 5.dp).size(12.dp).clip(CircleShape).background(BubuColor.Navy))
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text(pickup, style = BubuType.bodyLg.copy(fontWeight = FontWeight.Bold), maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(dropoff, style = BubuType.bodyLg.copy(fontWeight = FontWeight.Bold), maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

// ============================================================================ P24–P28 — driver found → completed (Arriving.dc, Trip.dc, Done.dc)
enum class TripPhase { FOUND, APPROACHING, ARRIVED, STARTED, COMPLETED, CANCELLED }

data class DriverInfo(val name: String, val rating: Double? = null, val trips: Int = 0, val vehicle: String? = null, val plate: String? = null, val phone: String? = null)

data class ActiveTripUiState(
    val phase: TripPhase, val driver: DriverInfo?, val pickup: String, val dropoff: String, val etaMinutes: Int? = null,
    val fareDzd: Double, val progress: Float = 0f, val vehicle: VehicleType = VehicleType.CAR,
    val payingCash: Boolean = false, val paymentError: Boolean = false, val paymentConfirmed: Boolean = false,
    val offline: Boolean = false, val loading: Boolean = false, val cancelReason: String? = null,
    val distanceKm: Double? = null, val durationMin: Int? = null,
    /** The safety code the passenger gives the driver. Shown only when the server provides one (never invented). */
    val pin: String? = null,
    /** Tip amounts (DZD) offered on the completed screen, and the one chosen. Chips show only when [ActiveTripActions.onTip] is set and this is not empty. */
    val tipOptionsDzd: List<Int> = emptyList(), val tipDzd: Int = 0,
)
data class ActiveTripActions(
    val onBack: () -> Unit = {}, val onSupport: () -> Unit = {}, val onCall: () -> Unit = {}, val onMessage: () -> Unit = {}, val onShare: () -> Unit = {},
    val onCancel: () -> Unit = {}, val onConfirmCash: () -> Unit = {}, val onRate: () -> Unit = {}, val onHome: () -> Unit = {}, val onRetry: () -> Unit = {},
    val onReceipt: () -> Unit = {},
    /** Red SOS chip (CONTRACTS_V2 §2) while the trip is live; null hides it. */
    val onSos: (() -> Unit)? = null,
    /** Tip chips on the completed screen; null hides them. */
    val onTip: ((Int) -> Unit)? = null,
)

@Composable
fun ActiveTripContent(state: ActiveTripUiState, actions: ActiveTripActions, liveMap: (@Composable (Modifier) -> Unit)? = null) {
    if (state.phase == TripPhase.COMPLETED && !state.loading) { RideCompletedContent(state, actions); return }
    when (state.phase) {
        TripPhase.STARTED -> TripScreen(state, actions, liveMap)
        TripPhase.CANCELLED -> CancelledTripScreen(state, actions)
        else -> ArrivingScreen(state, actions)
    }
}

@Composable
private fun phaseTitle(phase: TripPhase): String = stringResource(
    when (phase) {
        TripPhase.FOUND -> R.string.gp_trip_found; TripPhase.APPROACHING -> R.string.gp_trip_on_way; TripPhase.ARRIVED -> R.string.gp_trip_arrived
        TripPhase.STARTED -> R.string.gp_trip_started; TripPhase.COMPLETED -> R.string.gp_trip_completed; TripPhase.CANCELLED -> R.string.gp_trip_cancelled
    }
)

/** "Your driver arrives in 2 min": the minutes are BUBU blue. Falls back to the phase title when there is no ETA. */
@Composable
private fun ArrivingHeadline(state: ActiveTripUiState) {
    val minutes = state.etaMinutes?.takeIf { state.phase != TripPhase.ARRIVED }?.let { stringResource(R.string.gp_minutes_long, it) }
    val full = if (minutes != null) stringResource(R.string.nbr_arrives_in, minutes) else phaseTitle(state.phase)
    val text = buildAnnotatedString {
        append(full)
        if (minutes != null) { val i = full.indexOf(minutes); if (i >= 0) addStyle(SpanStyle(color = NBBlue), i, i + minutes.length) }
    }
    androidx.compose.material3.Text(
        text, style = BubuType.heading.copy(color = BubuColor.Navy, fontSize = 26.sp, lineHeight = 33.sp, fontWeight = FontWeight.ExtraBold),
        textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp),
    )
}

/** The dark driver card: avatar with a white ring, name, rating and car, round call and chat buttons. */
@Composable
private fun DarkDriverCard(d: DriverInfo, canContact: Boolean, actions: ActiveTripActions) {
    // Reference: no card, a big ringed avatar, the name and rating, round call and chat buttons on the night background.
    Row(
        Modifier.fillMaxWidth().heightIn(min = 104.dp).padding(horizontal = 4.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        NBAvatar(d.name, 96.dp, ring = true)
        Column(Modifier.weight(1f)) {
            Text(d.name, style = BubuType.heading.copy(color = BubuColor.Navy, fontSize = 19.sp, lineHeight = 23.sp, fontWeight = FontWeight.ExtraBold), maxLines = 2, overflow = TextOverflow.Ellipsis)
            val rating = d.rating?.takeIf { it > 0 }?.let { r -> stringResource(R.string.gp_rating_trips, r.toString().take(3), d.trips) }
            val sub = listOfNotNull(rating, d.vehicle).joinToString(" · ")
            if (sub.isNotBlank()) Text(sub, style = BubuType.body.copy(color = NBInkMuted, fontSize = 14.sp), maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (d.plate != null) Text(d.plate, style = BubuType.mono.copy(color = NBInkMuted, fontSize = 13.sp), maxLines = 1)
        }
        if (canContact && d.phone != null) {
            NBRoundButton("phone", stringResource(R.string.gp_call_driver), actions.onCall, bg = NBPage, tint = BubuColor.Navy)
            NBRoundButton("chat", stringResource(R.string.gp_message_driver), actions.onMessage, bg = NBPage, tint = BubuColor.Navy)
        }
    }
}

/** Arriving.dc: dark hero (headline, driver card, the white car driving in with its headlights) + white sheet with the dotted route. */
@Composable
private fun ArrivingScreen(state: ActiveTripUiState, actions: ActiveTripActions) {
    BoxWithConstraints(Modifier.fillMaxSize().background(nbLightBrush())) {
        val sheetMin = (maxHeight - 400.dp).coerceAtLeast(300.dp)
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            Column(Modifier.bubuDeblur(state.loading)) {
                Row(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 20.dp).padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (actions.onSos != null) dz.kherja.app.ui.screens.safety.SosChip(actions.onSos) else Spacer(Modifier.size(44.dp))
                    Spacer(Modifier.weight(1f))
                    NBRoundButton("support", stringResource(R.string.gp_support), actions.onSupport, bg = Color.White, tint = BubuColor.Navy, border = NBFieldBorder, shadow = true)
                }
                Spacer(Modifier.height(10.dp))
                ArrivingHeadline(state)
                Spacer(Modifier.height(18.dp))
                if (state.driver != null) Box(Modifier.padding(horizontal = 20.dp)) { DarkDriverCard(state.driver, state.phase != TripPhase.COMPLETED, actions) }
                // prototype: a navy glass card holding the white car glyph (no dark night scene on the light theme)
                Box(Modifier.fillMaxWidth().padding(top = 18.dp, bottom = 24.dp), contentAlignment = Alignment.Center) {
                    Box(
                        Modifier.size(width = 150.dp, height = 96.dp).bubuShadow(y = 18.dp, blur = 36.dp, shape = RoundedCornerShape(32.dp), color = BubuColor.Navy, alpha = 0.30f)
                            .clip(RoundedCornerShape(32.dp)).background(Brush.radialGradient(listOf(Color(0xFF2A4A93), BubuColor.Navy))),
                        contentAlignment = Alignment.Center,
                    ) { BubuIcon(if (state.vehicle == VehicleType.MOTORCYCLE) "two_wheeler" else "directions_car", size = 54.dp, tint = Color.White) }
                }
            }
            NBSheet(Modifier.heightIn(min = sheetMin)) {
                Column(Modifier.padding(horizontal = 22.dp).padding(top = 20.dp, bottom = 16.dp).navigationBarsPadding(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    OfflineStrip(state.offline)
                    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        NBRouteGlyph(Modifier.fillMaxHeight(), key = state.pickup)
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(18.dp)) {
                            Column {
                                Text(stringResource(R.string.rq_from), style = BubuType.bodySm.copy(fontSize = 13.sp))
                                Text(state.pickup.ifBlank { stringResource(R.string.gp_dash) }, style = BubuType.heading.copy(fontSize = 20.sp, fontWeight = FontWeight.ExtraBold), maxLines = 2, overflow = TextOverflow.Ellipsis)
                            }
                            Column {
                                Text(stringResource(R.string.rq_step_where), style = BubuType.bodyLg.copy(color = BubuColor.Blue, fontSize = 15.sp, fontWeight = FontWeight.Bold))
                                Text(state.dropoff.ifBlank { stringResource(R.string.gp_dash) }, style = BubuType.bodyLg.copy(fontSize = 19.sp, fontWeight = FontWeight.Bold, lineHeight = 25.sp), maxLines = 3, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                    if (state.phase == TripPhase.ARRIVED) Text(stringResource(R.string.gp_trip_arrived_body), style = BubuType.body.copy(color = BubuColor.TextSecondary))
                    if (state.pin != null) NBStagger(1) { PinCard(state.pin) }
                    NBCancelPill(stringResource(R.string.gp_cancel_ride), actions.onCancel, textColor = BubuColor.Navy, bg = Color(0xFFEDF0F6))
                }
            }
        }
    }
}

/** Grey card: lock, "Safety code to give your driver", the 4-6 digit code. */
@Composable
private fun PinCard(pin: String) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(NBPage).padding(horizontal = 18.dp, vertical = 14.dp).semantics(mergeDescendants = true) { contentDescription = pin.toList().joinToString(" ") },
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        BubuIcon("lock", size = 24.dp, tint = BubuColor.Blue)
        Text(stringResource(R.string.nbr_pin_title), style = BubuType.body.copy(color = BubuColor.TextSecondary), modifier = Modifier.weight(1f))
        Text(pin, style = BubuType.mono.copy(fontSize = 26.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 4.sp, color = BubuColor.Navy), maxLines = 1)
    }
}

/** "Agreed fare  450 DZD" and the payment way, on one grey line. */
@Composable
private fun FareLine(state: ActiveTripUiState) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(NBPage).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        BubuIcon("payments", size = 24.dp, tint = BubuColor.Navy)
        Column(Modifier.weight(1f)) {
            Text(stringResource(R.string.gp_agreed_fare), style = BubuType.bodyLg.copy(fontSize = 15.sp, fontWeight = FontWeight.Bold))
            Text(stringResource(R.string.gp_pay_cash), style = BubuType.bodySm)
        }
        Text(money(state.fareDzd), style = BubuType.priceSm.copy(fontSize = 18.sp, fontWeight = FontWeight.ExtraBold))
    }
}

/** Trip.dc: dark map with the route and the car, a navigation card on top, white sheet with the driver, the code, share and SOS. */
@Composable
private fun TripScreen(state: ActiveTripUiState, actions: ActiveTripActions, liveMap: (@Composable (Modifier) -> Unit)?) {
    val ctx = LocalContext.current
    val hasKey = remember { dz.kherja.app.ui.shared.hasGoogleMapsApiKey(ctx) }
    val live = liveMap != null && !LocalInspectionMode.current && hasKey
    val lang = bubuLang()
    val meta = listOfNotNull(state.etaMinutes?.let { stringResource(R.string.gp_minutes_short, it) }, state.distanceKm?.let { BubuFormat.distanceKm(it, lang) }).joinToString(" · ")
    BoxWithConstraints(Modifier.fillMaxSize().background(NBMap)) {
        val mapMod = Modifier.fillMaxWidth().height(maxHeight * 0.72f)
        if (live) liveMap!!(mapMod) else NBDarkMap(mapMod, progress = state.progress)
        Row(
            Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 20.dp).padding(top = 12.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            val shape = RoundedCornerShape(26.dp)
            Row(
                Modifier.weight(1f).heightIn(min = 72.dp).clip(shape).background(Color.White.copy(alpha = 0.92f)).border(1.dp, NBFieldBorder, shape).padding(horizontal = 18.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Box(Modifier.size(44.dp).clip(CircleShape).background(BubuColor.Navy), contentAlignment = Alignment.Center) { BubuIcon("navigation", size = 22.dp, tint = Color.White) }
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.nbr_heading_to, state.dropoff), style = BubuType.bodyLg.copy(color = BubuColor.Navy, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold), maxLines = 2, overflow = TextOverflow.Ellipsis)
                    if (meta.isNotEmpty()) Text(meta, style = BubuType.bodySm.copy(color = NBInkMuted, fontSize = 13.sp), maxLines = 1)
                }
            }
            NBRoundButton("support", stringResource(R.string.gp_support), actions.onSupport, bg = Color.White, tint = BubuColor.Navy, border = NBFieldBorder, shadow = true)
        }
        NBSheet(Modifier.align(Alignment.BottomCenter).heightIn(max = maxHeight * 0.62f)) {
            Column(
                Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(top = 14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                OfflineStrip(state.offline)
                if (state.driver != null) {
                    val d = state.driver
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        NBAvatar(d.name, 50.dp)
                        Column(Modifier.weight(1f)) {
                            Text(listOfNotNull(d.name, d.vehicle).joinToString(" · "), style = BubuType.bodyLg.copy(fontSize = 18.sp, fontWeight = FontWeight.ExtraBold), maxLines = 2, overflow = TextOverflow.Ellipsis)
                            if (d.plate != null) Text(d.plate, style = BubuType.bodySm.copy(fontSize = 13.sp), maxLines = 1)
                        }
                        if (d.phone != null) {
                            NBRoundButton("phone", stringResource(R.string.gp_call_driver), actions.onCall, bg = NBPage, tint = BubuColor.Navy)
                            NBRoundButton("chat", stringResource(R.string.gp_message_driver), actions.onMessage, bg = NBPage, tint = BubuColor.Navy)
                        }
                    }
                }
                if (state.pin != null) NBStagger(1) { PinCard(state.pin) }
                NBStagger(2) { FareLine(state) }
            }
            Row(
                Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 20.dp).padding(top = 12.dp, bottom = 16.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(Modifier.weight(1f)) { BubuButton(stringResource(R.string.gp_share_ride), actions.onShare, height = 56.dp, leadingIcon = "share") }
                if (actions.onSos != null) {
                    val sosLabel = stringResource(R.string.v2_sos_open_a11y)
                    Row(
                        Modifier.width(128.dp).heightIn(min = 56.dp).clip(RoundedCornerShape(28.dp)).background(NBDanger).pressScale(actions.onSos).semantics { contentDescription = sosLabel; role = Role.Button },
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                    ) {
                        BubuIcon("verified_user", size = 20.dp, tint = Color.White)
                        Text(stringResource(R.string.v2_sos), style = BubuType.bodyLg.copy(color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold))
                    }
                }
            }
        }
    }
}

@Composable
private fun CancelledTripScreen(state: ActiveTripUiState, actions: ActiveTripActions) {
    BubuPage(
        stringResource(R.string.gp_trip_cancelled), onBack = actions.onBack, backDescription = stringResource(R.string.gp_back),
        footer = { BubuButton(stringResource(R.string.gp_back_home), actions.onHome, trailingIcon = "arrow_forward", height = 60.dp) },
    ) {
        OfflineStrip(state.offline)
        GlassCard(Modifier.fillMaxWidth(), contentPadding = 24.dp) {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(Modifier.size(72.dp).clip(CircleShape).background(BubuColor.DangerSoft), contentAlignment = Alignment.Center) { BubuIcon("close", size = 36.dp, tint = BubuColor.Danger) }
                Text(stringResource(R.string.gp_trip_cancelled), style = BubuType.heading, textAlign = TextAlign.Center)
                Text(state.cancelReason ?: stringResource(R.string.gp_trip_cancelled_body), style = BubuType.body.copy(color = BubuColor.TextSecondary), textAlign = TextAlign.Center)
            }
        }
    }
}

// ============================================================================ P28 — ride completed (Done.dc: dark hero with ring, check, confetti, count-up amount + white sheet)
@Composable
fun RideCompletedContent(state: ActiveTripUiState, actions: ActiveTripActions) {
    val lang = bubuLang()
    val still = nbStill()
    val amount = rememberCountUp(state.fareDzd)
    val pop = remember { Animatable(if (still) 1f else 0.5f) }
    LaunchedEffect(Unit) { if (!still) pop.animateTo(1f, spring(dampingRatio = 0.45f, stiffness = 260f)) }
    val driverName = state.driver?.name
    val sub = listOfNotNull(
        stringResource(R.string.gs_cash),
        state.distanceKm?.let { BubuFormat.distanceKm(it, lang) },
        state.durationMin?.let { stringResource(R.string.gp_minutes_short, it) },
    ).joinToString(" · ")
    Box(Modifier.fillMaxSize().background(nbLightBrush())) {
        Canvas(Modifier.fillMaxWidth().height(360.dp)) {
            val c = Offset(size.width / 2f, 150.dp.toPx())
            drawCircle(Brush.radialGradient(listOf(NBBlue.copy(alpha = 0.10f), Color.Transparent), c, 190.dp.toPx()), 190.dp.toPx(), c)
        }
        Column(Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxWidth().statusBarsPadding().padding(top = 28.dp, bottom = 22.dp), contentAlignment = Alignment.TopCenter) {
                BubuConfetti(Modifier.fillMaxWidth().height(260.dp), key = state.paymentConfirmed)
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.size(150.dp), contentAlignment = Alignment.Center) {
                        Canvas(Modifier.fillMaxSize()) {
                            drawCircle(BubuColor.Navy.copy(alpha = 0.05f), 62.dp.toPx() * pop.value.coerceAtLeast(0f))
                            drawCircle(BubuColor.Navy.copy(alpha = 0.09f), 54.dp.toPx() * pop.value.coerceAtLeast(0f))
                        }
                        Box(
                            Modifier.size(96.dp).graphicsLayer { scaleX = pop.value; scaleY = pop.value }
                                .bubuShadow(y = 18.dp, blur = 40.dp, shape = CircleShape, color = BubuColor.Navy, alpha = 0.35f)
                                .clip(CircleShape).background(Brush.radialGradient(listOf(Color(0xFF2A4A93), BubuColor.Navy))),
                            contentAlignment = Alignment.Center,
                        ) { DrawCheck(Modifier.size(52.dp), still) }
                    }
                    Spacer(Modifier.height(10.dp))
                    Text(stringResource(R.string.gs_arrived_title), style = BubuType.title.copy(color = BubuColor.Navy, fontSize = 30.sp, fontWeight = FontWeight.ExtraBold), textAlign = TextAlign.Center)
                    Spacer(Modifier.height(10.dp))
                    Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(BubuFormat.number(amount.toLong(), lang), style = BubuType.displayLg.copy(color = BubuColor.Navy, fontSize = 48.sp, lineHeight = 52.sp, fontWeight = FontWeight.ExtraBold), maxLines = 1)
                        Text(BubuFormat.currency(lang), style = BubuType.heading.copy(color = NBBlue, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold), modifier = Modifier.padding(bottom = 6.dp), maxLines = 1)
                    }
                    Spacer(Modifier.height(10.dp))
                    Text(sub, style = BubuType.body.copy(color = NBInkMuted, fontSize = 14.sp), textAlign = TextAlign.Center)
                }
            }
            NBSheet(Modifier.weight(1f)) {
                Column(
                    Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 22.dp).padding(top = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    if (driverName != null) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            NBAvatar(driverName, 52.dp)
                            Column(Modifier.weight(1f)) {
                                Text(stringResource(R.string.gs_rating_how, driverName), style = BubuType.bodyLg.copy(fontSize = 18.sp, fontWeight = FontWeight.ExtraBold))
                                Text(stringResource(R.string.gp_rating_thanks_body), style = BubuType.bodySm.copy(fontSize = 13.sp))
                            }
                        }
                        NBPopStars(0, 34.dp, { actions.onRate() }, { stringResource(R.string.gp_rate_n_stars, it) }, Modifier.align(Alignment.CenterHorizontally))
                    }
                    val tips = state.tipOptionsDzd
                    if (actions.onTip != null && tips.isNotEmpty()) {
                        Text(stringResource(R.string.nbr_tip_title, driverName ?: stringResource(R.string.gp_driver)), style = BubuType.label.copy(fontWeight = FontWeight.Bold))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            TipChip(stringResource(R.string.rq_offer_no_thanks), state.tipDzd == 0, Modifier.weight(1f)) { actions.onTip.invoke(0) }
                            tips.forEach { t -> TipChip(money(t.toDouble()), state.tipDzd == t, Modifier.weight(1f)) { actions.onTip.invoke(t) } }
                        }
                    }
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 62.dp).clip(RoundedCornerShape(22.dp)).background(NBPage).padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        BubuIcon("payments", size = 24.dp, tint = BubuColor.Navy)
                        Text(stringResource(if (state.paymentConfirmed) R.string.gs_cash_paid else R.string.gs_cash_due), style = BubuType.bodyLg.copy(fontSize = 15.sp, fontWeight = FontWeight.Bold), modifier = Modifier.weight(1f))
                        Text(money(state.fareDzd), style = BubuType.priceSm.copy(fontSize = 15.sp, fontWeight = FontWeight.ExtraBold))
                    }
                    if (!state.paymentConfirmed) Text(stringResource(R.string.gp_cash_note), style = BubuType.bodySm.copy(color = BubuColor.TextSecondary), textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                    if (state.paymentError) BubuInlineError(stringResource(R.string.gp_cash_failed))
                }
                Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 22.dp).padding(top = 8.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (state.paymentConfirmed) {
                        BubuButton(stringResource(R.string.nbr_finish), actions.onHome, height = 60.dp, trailingIcon = "arrow_forward")
                        BubuTextButton(stringResource(R.string.gs_view_receipt), actions.onReceipt, Modifier.fillMaxWidth())
                    } else {
                        BubuButton(stringResource(R.string.gp_confirm_cash), actions.onConfirmCash, loading = state.payingCash, enabled = !state.offline, height = 60.dp, trailingIcon = "arrow_forward")
                    }
                }
            }
        }
    }
}

/** Tip choice: navy pill when chosen, 1.5 dp outline otherwise. */
@Composable
private fun TipChip(text: String, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(25.dp)
    Box(
        modifier.heightIn(min = 50.dp).clip(shape).let { if (selected) it.background(BubuColor.Navy) else it.border(1.5.dp, NBFieldBorder, shape) }
            .pressScale(onClick).semantics { role = Role.RadioButton; this.selected = selected },
        contentAlignment = Alignment.Center,
    ) { Text(text, style = BubuType.bodyLg.copy(color = if (selected) Color.White else BubuColor.Navy, fontSize = 15.sp, fontWeight = FontWeight.Bold), maxLines = 2, textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = 6.dp)) }
}

// ============================================================================ P29 — rating
data class RatingUiState(
    val driverName: String, val stars: Int = 5, val tags: List<String> = emptyList(), val selectedTags: Set<String> = emptySet(),
    val comment: String = "", val submitting: Boolean = false, val errorKey: String? = null, val submitted: Boolean = false,
    val subtitle: String? = null,
)
data class RatingActions(
    val onStars: (Int) -> Unit = {}, val onTag: (String) -> Unit = {}, val onComment: (String) -> Unit = {}, val onSubmit: () -> Unit = {},
    val onSkip: () -> Unit = {}, val onDone: () -> Unit = {},
)

@Composable
fun RideRatingContent(state: RatingUiState, actions: RatingActions) {
    if (state.submitted) {
        StitchPage(footer = { BubuButton(stringResource(R.string.gp_receipt_view), actions.onDone, trailingIcon = "arrow_forward") }) {
            dz.kherja.app.ui.glass.SuccessState(stringResource(R.string.gp_rating_thanks), body = stringResource(R.string.gp_rating_thanks_body))
        }
        return
    }
    // Skip pill (start) · title · centred white card (avatar, "How was X?", stars, tag chips, comment) · navy Submit
    StitchPage(
        header = {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.defaultMinSize(minHeight = 48.dp).pressScale(actions.onSkip).clip(RoundedCornerShape(BubuRadius.Pill)).background(Color.White).padding(horizontal = 18.dp), contentAlignment = Alignment.Center) {
                    Text(stringResource(R.string.gp_skip), style = BubuType.labelMd.copy(color = BubuColor.TextSecondary))
                }
                Text(stringResource(R.string.gp_rating_title), style = BubuType.section, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
                Spacer(Modifier.width(60.dp))
            }
        },
        footer = { BubuButton(stringResource(R.string.gp_rating_submit), actions.onSubmit, loading = state.submitting, enabled = state.stars in 1..5, height = 60.dp, trailingIcon = "arrow_forward") },
    ) {
        GlassCard(Modifier.fillMaxWidth(), contentPadding = 24.dp) {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                NBAvatar(state.driverName, 64.dp)
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(stringResource(R.string.gs_rating_how, state.driverName), style = BubuType.section.copy(fontSize = 20.sp, fontWeight = FontWeight.ExtraBold), textAlign = TextAlign.Center)
                    if (state.subtitle != null) Text(state.subtitle, style = BubuType.bodySm.copy(color = BubuColor.TextSecondary), textAlign = TextAlign.Center)
                }
                NBPopStars(state.stars, 36.dp, actions.onStars, { stringResource(R.string.gp_rate_n_stars, it) })
                androidx.compose.foundation.layout.FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    state.tags.forEach { t ->
                        val sel = t in state.selectedTags
                        Box(
                            Modifier.heightIn(min = 48.dp).clip(RoundedCornerShape(BubuRadius.Pill)).background(if (sel) BubuColor.Navy else NBPage).pressScale({ actions.onTag(t) })
                                .padding(horizontal = 18.dp).semantics { role = Role.Checkbox; this.selected = sel },
                            contentAlignment = Alignment.Center,
                        ) { Text(t, style = BubuType.label.copy(color = if (sel) Color.White else BubuColor.Navy)) }
                    }
                }
                BubuTextField(state.comment, actions.onComment, placeholder = stringResource(R.string.gp_rating_comment), singleLine = false, minHeight = 80.dp)
                if (state.errorKey != null) BubuInlineError(stringResource(when (state.errorKey) {
                    "rating_no_trip" -> R.string.gp_rating_no_trip
                    "rating_queued" -> R.string.gp_rating_queued
                    "rating_already" -> R.string.gp_rating_already
                    else -> R.string.error_generic
                }))
            }
        }
    }
}

// ============================================================================ P30 — receipt
data class ReceiptUiState(
    val loading: Boolean = false, val error: Boolean = false, val notAvailable: Boolean = false,
    val receiptNumber: String? = null, val date: String? = null, val pickup: String = "", val dropoff: String = "",
    val driverName: String? = null, val vehicle: String? = null, val fareDzd: Double = 0.0, val paymentStatusPaid: Boolean = false,
    val distanceKm: Double? = null, val durationMin: Int? = null,
)
data class ReceiptActions(val onBack: () -> Unit = {}, val onShare: () -> Unit = {}, val onDone: () -> Unit = {}, val onRetry: () -> Unit = {}, val onSupport: () -> Unit = {})

@Composable
fun RideReceiptContent(state: ReceiptUiState, actions: ReceiptActions) {
    // back + centred title · white card (mono #id + date + status pill, route, key/value rows, Total Paid) · navy Back to Home
    StitchPage(
        header = { StitchHeader(actions.onBack, stringResource(R.string.gp_back), title = stringResource(R.string.gp_receipt_title), endIcon = if (!state.loading && !state.error && !state.notAvailable) "share" else null, onEnd = actions.onShare, endDescription = stringResource(R.string.gp_receipt_share)) },
        footer = { BubuButton(stringResource(R.string.gs_back_home), actions.onDone, trailingIcon = "arrow_forward", height = 60.dp) },
    ) {
        Reveal(state.loading) {
          when {
              state.loading -> { SkeletonCard(lines = 4); SkeletonCard(lines = 3) }
              state.error -> ErrorState(stringResource(R.string.gp_receipt_error), body = stringResource(R.string.gp_receipt_error_body), retryText = stringResource(R.string.gp_retry), onRetry = actions.onRetry)
              state.notAvailable -> dz.kherja.app.ui.glass.EmptyState(stringResource(R.string.gp_receipt_none), body = stringResource(R.string.gp_receipt_none_body), illustration = "document_stack")
              else -> {
                  GlassCard(Modifier.fillMaxWidth(), contentPadding = 24.dp) {
                      Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.SpaceBetween) {
                          Column(Modifier.weight(1f)) {
                              Text("#" + (state.receiptNumber ?: stringResource(R.string.gp_dash)), style = BubuType.mono.copy(color = BubuColor.Blue, fontSize = 18.sp))
                              if (state.date != null) Text(state.date, style = BubuType.bodySm.copy(color = BubuColor.TextSecondary))
                          }
                          StatusBadge(stringResource(if (state.paymentStatusPaid) R.string.gs_completed else R.string.gp_status_pending), if (state.paymentStatusPaid) BubuStatus.Success else BubuStatus.Warning)
                      }
                      BubuDivider(Modifier.padding(vertical = 14.dp))
                      RouteLines(state.pickup, state.dropoff)
                      BubuDivider(Modifier.padding(vertical = 14.dp))
                      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                          if (state.driverName != null) ReceiptRow(stringResource(R.string.gp_driver), state.driverName)
                          if (state.vehicle != null) ReceiptRow(stringResource(R.string.gp_vehicle), state.vehicle)
                          if (state.distanceKm != null) ReceiptRow(stringResource(R.string.gp_distance), BubuFormat.distanceKm(state.distanceKm, bubuLang()))
                          ReceiptRow(stringResource(R.string.gs_payment_method), stringResource(R.string.gs_cash))
                      }
                      BubuDivider(Modifier.padding(vertical = 14.dp))
                      Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                          Text(stringResource(R.string.gs_total_paid), style = BubuType.section)
                          Text(money(state.fareDzd), style = BubuType.heading.copy(color = BubuColor.Blue, fontWeight = FontWeight.ExtraBold))
                      }
                  }
                  BubuTextButton(stringResource(R.string.gp_report_problem), actions.onSupport, modifier = Modifier.fillMaxWidth())
              }
          }
        }
    }
}

@Composable
private fun ReceiptRow(k: String, v: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text(k, style = BubuType.body.copy(color = BubuColor.TextSecondary)); Text(v, style = BubuType.label, textAlign = TextAlign.End, modifier = Modifier.padding(start = 12.dp))
    }
}

// ============================================================================ P31 — cancel ride
data class CancelRideUiState(val reasons: List<Pair<String, String>>, val selected: String? = null, val busy: Boolean = false, val showFeeNote: Boolean = false)
data class CancelRideActions(val onBack: () -> Unit = {}, val onSelect: (String) -> Unit = {}, val onConfirm: () -> Unit = {}, val onKeep: () -> Unit = {})

@Composable
fun CancelRideContent(state: CancelRideUiState, actions: CancelRideActions) {
    BubuPage(
        stringResource(R.string.gp_cancel_title), onBack = actions.onBack, backDescription = stringResource(R.string.gp_back), subtitle = stringResource(R.string.gp_cancel_sub),
        footer = {
            BubuButton(stringResource(R.string.gp_cancel_confirm), actions.onConfirm, style = BubuButtonStyle.Destructive, danger = true, enabled = state.selected != null, loading = state.busy, height = 60.dp)
            BubuButton(stringResource(R.string.gp_cancel_keep), actions.onKeep, style = BubuButtonStyle.Glass, height = 52.dp, enabled = !state.busy)
        }
    ) {
        state.reasons.forEach { (key, label) ->
            val sel = state.selected == key
            val shape = RoundedCornerShape(22.dp)
            Row(
                Modifier.fillMaxWidth().heightIn(min = 60.dp).clip(shape).background(if (sel) Color(0xFFEEF5FF) else Color.White).border(if (sel) 2.dp else 1.5.dp, if (sel) NBBlue else Color(0xFFE0E6F2), shape)
                    .pressScale({ actions.onSelect(key) }).padding(horizontal = 18.dp, vertical = 10.dp).semantics { role = Role.RadioButton; this.selected = sel },
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(label, style = BubuType.bodyLg.copy(fontSize = 16.sp, fontWeight = FontWeight.Bold), modifier = Modifier.weight(1f))
                dz.kherja.app.ui.glass.BubuRadio(sel)
            }
        }
    }
}

/** Trip-complete check: the white tick draws itself (prototype: stroke-dashoffset after the pop). Still -> fully drawn. */
@Composable
private fun DrawCheck(modifier: Modifier, still: Boolean) {
    val p = remember { Animatable(if (still) 1f else 0f) }
    LaunchedEffect(Unit) { if (!still) { kotlinx.coroutines.delay(450); p.animateTo(1f, tween(500, easing = androidx.compose.animation.core.FastOutSlowInEasing)) } }
    Canvas(modifier) {
        val u = size.width / 24f
        val path = androidx.compose.ui.graphics.Path().apply { moveTo(5f * u, 12f * u); lineTo(10f * u, 17f * u); lineTo(19f * u, 7f * u) }
        drawTrimmedPath(path, p.value, Color.White, 2.6f * u)
    }
}
