@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package dz.kherja.app.ui.screens.passenger.glass

import dz.kherja.app.ui.glass.StageBackground
import dz.kherja.app.ui.glass.StageEyebrow
import dz.kherja.app.ui.glass.StageDisplay
import dz.kherja.app.ui.glass.StageGlassCircle
import dz.kherja.app.ui.glass.StageRouteCard
import dz.kherja.app.ui.glass.StageCodeCard
import dz.kherja.app.ui.glass.StageRollingText
import dz.kherja.app.ui.glass.StageWhiteCard
import dz.kherja.app.ui.glass.StageLink
import dz.kherja.app.ui.glass.StageLogo
import dz.kherja.app.ui.glass.boardStagger
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.imePadding

import dz.kherja.app.ui.glass.whiteGlass
import dz.kherja.app.ui.glass.vehicleWell
import dz.kherja.app.ui.glass.BoardArrivingVehicle
import dz.kherja.app.ui.glass.BoardVehicle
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
fun RideSearchContent(state: RideSearchUiState, actions: RideSearchActions, liveMap: (@Composable (Modifier) -> Unit)? = null) {
    val failed = state.phase == SearchPhase.SYNC_FAILED || state.phase == SearchPhase.NO_DRIVER
    val hasOffers = state.phase == SearchPhase.OFFERS || state.phase == SearchPhase.ACCEPTING
    BoxWithConstraints(Modifier.fillMaxSize().background(nbLightBrush())) {
        // The real map of your route while drivers answer — the radar is only the fallback
        // when no map is available (previews, snapshots, no network).
        val topH = maxHeight * (if (hasOffers) 0.34f else 0.52f)
        if (liveMap != null) liveMap(Modifier.fillMaxWidth().height(topH))
        else NBRadar(Modifier.fillMaxWidth().height(topH), active = state.phase == SearchPhase.SEARCHING || hasOffers)
        Box(Modifier.statusBarsPadding().padding(start = 20.dp, top = 12.dp)) {
            NBRoundButton("arrow_back", stringResource(R.string.gp_back), actions.onBack, bg = Color.White, tint = BubuColor.Navy, border = NBFieldBorder, shadow = true)
        }
        NBSheet(Modifier.align(Alignment.BottomCenter).heightIn(min = maxHeight * (if (hasOffers) 0.60f else 0.46f), max = maxHeight * (if (hasOffers) 0.82f else 0.70f))) {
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
    Column(Modifier.fillMaxWidth().graphicsLayer { alpha = dim }.clip(shape).background(Color.White).border(1.5.dp, Color(0xFFE7E4DF), shape).padding(horizontal = 14.dp, vertical = 12.dp)) {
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
                if (!waitingForDriver) BubuButton(stringResource(R.string.rq_accept_for, money(o.priceDzd)), { actions.onAccept(o) }, style = BubuButtonStyle.Primary, height = 48.dp, enabled = open, loading = busy || o.busy)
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
            Box(Modifier.weight(1f).width(2.dp).background(Color(0xFF80868C)))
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
        else -> ArrivingScreen(state, actions, liveMap)
    }
}

@Composable
private fun phaseTitle(phase: TripPhase): String = stringResource(
    when (phase) {
        TripPhase.FOUND -> R.string.gp_trip_found; TripPhase.APPROACHING -> R.string.gp_trip_on_way; TripPhase.ARRIVED -> R.string.gp_trip_arrived
        TripPhase.STARTED -> R.string.gp_trip_started; TripPhase.COMPLETED -> R.string.gp_trip_completed; TripPhase.CANCELLED -> R.string.gp_trip_cancelled
    }
)

/**
 * Stage driver-arriving scene (deep purple): "VOTRE CHAUFFEUR" eyebrow, "Arrive dans / N min" display (the REAL ETA; the
 * number slides up when it changes), a night map card (the live map when available), the white driver card, the lime ride
 * code (only a real one), the from → to card, then "Partager le trajet" (white pill) and "Annuler".
 */
@Composable
private fun ArrivingScreen(state: ActiveTripUiState, actions: ActiveTripActions, liveMap: (@Composable (Modifier) -> Unit)? = null) {
    val live = liveMap != null && !LocalInspectionMode.current
    val eta = state.etaMinutes?.takeIf { state.phase != TripPhase.ARRIVED }
    StageBackground {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).navigationBarsPadding()) {
            Column(Modifier.bubuDeblur(state.loading)) {
                Row(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 14.dp).padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    StageGlassCircle("arrow_back", actions.onBack, stringResource(R.string.gp_back), mirror = true)
                    StageEyebrow(stringResource(R.string.stage_your_driver), Modifier.weight(1f).padding(horizontal = 8.dp), onDark = true)
                    if (actions.onSos != null) dz.kherja.app.ui.screens.safety.SosChip(actions.onSos)
                    StageGlassCircle("support_agent", actions.onSupport, stringResource(R.string.gp_support))
                }
                Column(Modifier.padding(horizontal = 20.dp).padding(top = 14.dp).boardStagger(0)) {
                    if (eta != null) {
                        Text(stringResource(R.string.stage_arrives_in), style = BubuType.displayLg.copy(fontSize = 40.sp, lineHeight = 42.sp, color = Color.White))
                        StageRollingText(eta, stringResource(R.string.stage_minutes, eta), BubuType.displayLg.copy(fontSize = 40.sp, lineHeight = 42.sp, color = BubuColor.Lilac))
                    } else StageDisplay(phaseTitle(state.phase), null, size = 34)
                    if (state.phase == TripPhase.ARRIVED) Text(stringResource(R.string.gp_trip_arrived_body), style = BubuType.body.copy(color = BubuColor.Lavender), modifier = Modifier.padding(top = 6.dp))
                }
                Box(
                    Modifier.padding(horizontal = 20.dp).padding(top = 16.dp).boardStagger(1).fillMaxWidth().height(160.dp)
                        .clip(RoundedCornerShape(24.dp)).border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(24.dp))
                ) {
                    if (live) liveMap!!(Modifier.fillMaxSize()) else dz.kherja.app.ui.glass.BoardMap(Modifier.fillMaxSize(), route = dz.kherja.app.ui.glass.BOARD_ROUTE, night = true)
                }
            }
            Column(Modifier.padding(horizontal = 20.dp).padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OfflineStrip(state.offline)
                if (state.driver != null) Box(Modifier.boardStagger(2)) { StageDriverCard(state.driver, state.phase != TripPhase.COMPLETED, actions) }
                if (state.pin != null) Box(Modifier.boardStagger(3)) { PinCard(state.pin) }
                Box(Modifier.boardStagger(4)) {
                    StageRouteCard(
                        state.pickup.ifBlank { stringResource(R.string.stage_current_position) },
                        state.dropoff.ifBlank { stringResource(R.string.gp_dash) } + if (state.fareDzd > 0) " · " + money(state.fareDzd) else "",
                    )
                }
            }
            Spacer(Modifier.weight(1f).heightIn(min = 20.dp))
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(top = 12.dp, bottom = 18.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            ) {
                BubuButton(stringResource(R.string.safety_share_trip), actions.onShare, Modifier.weight(1f, fill = false).widthIn(min = 200.dp), style = BubuButtonStyle.Accent, leadingIcon = "share")
                StageLink(stringResource(R.string.gp_cancel_ride), actions.onCancel, onDark = true)
            }
        }
    }
}

/** White driver card on the stage: lilac initials, bold name, car · rating ★ (real values only), lavender call / message circles. */
@Composable
private fun StageDriverCard(d: DriverInfo, canContact: Boolean, actions: ActiveTripActions) {
    val rating = d.rating?.takeIf { it > 0 }?.let { r -> r.toString().take(3) + " ★" }
    val sub = listOfNotNull(d.vehicle, rating).joinToString(" · ")
    StageWhiteCard(padding = 14.dp) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            NBAvatar(d.name, 48.dp)
            Column(Modifier.weight(1f)) {
                Text(d.name, style = BubuType.section.copy(color = BubuColor.Ink), maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (sub.isNotBlank()) Text(sub, style = BubuType.caption, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (d.plate != null) Text(d.plate, style = BubuType.caption.copy(fontFeatureSettings = "tnum"), maxLines = 1)
            }
            if (canContact && d.phone != null) {
                dz.kherja.app.ui.glass.StageCircleButton("call", actions.onCall, stringResource(R.string.gp_call_driver))
                dz.kherja.app.ui.glass.StageCircleButton("chat", actions.onMessage, stringResource(R.string.gp_message_driver))
            }
        }
    }
}

/** Lime ride-code card: "CODE DE COURSE / Donnez-le au chauffeur / 4827" (the server's code only). */
@Composable
private fun PinCard(pin: String) {
    StageCodeCard(stringResource(R.string.stage_ride_code), stringResource(R.string.stage_ride_code_hint), pin)
}

/** "Agreed fare  450 DZD" and the payment way, on one grey line. */
@Composable
private fun FareLine(state: ActiveTripUiState) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(BubuColor.Tint).border(1.dp, BubuColor.Lavender, RoundedCornerShape(20.dp)).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(Modifier.size(36.dp).clip(CircleShape).background(BubuColor.Lavender), contentAlignment = Alignment.Center) { BubuIcon("account_balance_wallet", size = 17.dp, tint = BubuColor.StageDeep) }
        Column(Modifier.weight(1f)) {
            Text(stringResource(R.string.gp_agreed_fare), style = BubuType.bodyLg.copy(fontSize = 16.sp, fontWeight = FontWeight.Bold, color = BubuColor.Ink))
            Text(stringResource(R.string.gp_pay_cash), style = BubuType.bodySm)
        }
        Text(money(state.fareDzd), style = BubuType.priceSm.copy(fontSize = 18.sp, fontWeight = FontWeight.Bold, color = BubuColor.Electric))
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
    BoxWithConstraints(Modifier.fillMaxSize().background(Color.White)) {
        val mapMod = Modifier.fillMaxWidth().height(maxHeight * 0.72f)
        if (live) liveMap!!(mapMod) else NBDarkMap(mapMod, progress = state.progress)
        Row(
            Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 20.dp).padding(top = 12.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            val shape = RoundedCornerShape(26.dp)
            Row(
                Modifier.weight(1f).heightIn(min = 72.dp).whiteGlass(shape).padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Box(Modifier.size(44.dp).clip(CircleShape).background(BubuColor.StageDeep), contentAlignment = Alignment.Center) { BubuIcon("navigation", size = 22.dp, tint = BubuColor.Lime) }
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.nbr_heading_to, state.dropoff), style = BubuType.bodyLg.copy(color = BubuColor.Ink, fontSize = 17.sp, fontWeight = FontWeight.Bold), maxLines = 2, overflow = TextOverflow.Ellipsis)
                    if (meta.isNotEmpty()) Text(meta, style = BubuType.bodySm.copy(color = NBInkMuted, fontSize = 13.sp), maxLines = 1)
                }
            }
            dz.kherja.app.ui.glass.GlassIconButton("support_agent", actions.onSupport, size = 44.dp, contentDescription = stringResource(R.string.gp_support))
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
                            Text(listOfNotNull(d.name, d.vehicle).joinToString(" · "), style = BubuType.section.copy(color = BubuColor.Ink), maxLines = 2, overflow = TextOverflow.Ellipsis)
                            if (d.plate != null) Text(d.plate, style = BubuType.bodySm.copy(fontSize = 13.sp), maxLines = 1)
                        }
                        if (d.phone != null) {
                            dz.kherja.app.ui.glass.StageCircleButton("call", actions.onCall, stringResource(R.string.gp_call_driver))
                            dz.kherja.app.ui.glass.StageCircleButton("chat", actions.onMessage, stringResource(R.string.gp_message_driver))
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
                Box(Modifier.weight(1f)) { BubuButton(stringResource(R.string.gp_share_ride), actions.onShare, leadingIcon = "share") }
                if (actions.onSos != null) {
                    val sosLabel = stringResource(R.string.v2_sos_open_a11y)
                    Row(
                        Modifier.width(128.dp).heightIn(min = 52.dp).clip(RoundedCornerShape(28.dp)).background(NBDanger).pressScale(actions.onSos).semantics { contentDescription = sosLabel; role = Role.Button },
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
        footer = { BubuButton(stringResource(R.string.gp_back_home), actions.onHome, trailingIcon = "arrow_forward") },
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

// ============================================================================ P28 — ride completed (stage "arrived": white page, lilac light, vehicle hero, count-up amount)
/**
 * Stage arrived screen: logo + "COURSE TERMINÉE", the vehicle in its lavender well with the electric check, "VOUS ÊTES ARRIVÉ",
 * the REAL fare counting up (600 ms, tabular digits), the real payment / distance / time line, "Comment était votre trajet ?"
 * with the stars (tap → the rating screen), and the payment step the trip still needs (confirm cash / finish).
 */
@Composable
fun RideCompletedContent(state: ActiveTripUiState, actions: ActiveTripActions) {
    val lang = bubuLang()
    val amount = rememberCountUp(state.fareDzd)
    val driverName = state.driver?.name
    val sub = listOfNotNull(
        stringResource(if (state.paymentConfirmed) R.string.vb_paid_cash else R.string.gs_cash),
        state.distanceKm?.let { BubuFormat.distanceKm(it, lang) },
        state.durationMin?.let { stringResource(R.string.gp_minutes_short, it) },
    ).joinToString(" · ")
    dz.kherja.app.ui.glass.BoardBackground {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(top = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                StageLogo()
                Spacer(Modifier.weight(1f))
                StageEyebrow(stringResource(R.string.stage_ride_done))
            }
            Column(
                Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(top = 18.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Box(Modifier.fillMaxWidth().height(168.dp).boardStagger(0).vehicleWell(RoundedCornerShape(24.dp)), contentAlignment = Alignment.Center) {
                    BubuConfetti(Modifier.fillMaxSize(), key = state.paymentConfirmed)
                    BoardArrivingVehicle(if (state.vehicle == VehicleType.MOTORCYCLE) BoardVehicle.Moto else BoardVehicle.Car, Modifier.width(220.dp), key = "done")
                    dz.kherja.app.ui.glass.GlassCheckCircle(Modifier.align(Alignment.TopEnd).padding(14.dp), size = 44.dp)
                }
                Column(Modifier.fillMaxWidth().boardStagger(1), horizontalAlignment = Alignment.CenterHorizontally) {
                    StageEyebrow(stringResource(R.string.stage_you_arrived))
                    Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(BubuFormat.number(amount.toLong(), lang), style = BubuType.displayLg.copy(color = BubuColor.Electric, fontSize = 52.sp, lineHeight = 56.sp, fontFeatureSettings = "tnum"), maxLines = 1)
                        Text(BubuFormat.currency(lang), style = BubuType.displayLg.copy(color = BubuColor.Electric, fontSize = 40.sp, lineHeight = 52.sp), maxLines = 1)
                    }
                    Text(sub, style = BubuType.caption, textAlign = TextAlign.Center)
                }
                if (driverName != null) Column(Modifier.fillMaxWidth().boardStagger(2), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(stringResource(R.string.stage_how_was_trip), style = BubuType.heading.copy(color = BubuColor.Ink), textAlign = TextAlign.Center)
                    NBPopStars(0, 34.dp, { actions.onRate() }, { stringResource(R.string.gp_rate_n_stars, it) })
                }
                val tips = state.tipOptionsDzd
                if (actions.onTip != null && tips.isNotEmpty()) {
                    Text(stringResource(R.string.nbr_tip_title, driverName ?: stringResource(R.string.gp_driver)), style = BubuType.label.copy(fontWeight = FontWeight.Bold, color = BubuColor.Ink), modifier = Modifier.fillMaxWidth())
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        TipChip(stringResource(R.string.rq_offer_no_thanks), state.tipDzd == 0, Modifier.weight(1f)) { actions.onTip.invoke(0) }
                        tips.forEach { t -> TipChip(money(t.toDouble()), state.tipDzd == t, Modifier.weight(1f)) { actions.onTip.invoke(t) } }
                    }
                }
                if (!state.paymentConfirmed) {
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 60.dp).clip(RoundedCornerShape(20.dp)).background(BubuColor.Tint).border(1.dp, BubuColor.Lavender, RoundedCornerShape(20.dp)).padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Box(Modifier.size(36.dp).clip(CircleShape).background(BubuColor.Lavender), contentAlignment = Alignment.Center) { BubuIcon("account_balance_wallet", size = 17.dp, tint = BubuColor.StageDeep) }
                        Text(stringResource(R.string.gs_cash_due), style = BubuType.bodyLg.copy(fontSize = 16.sp, fontWeight = FontWeight.Bold, color = BubuColor.Ink), modifier = Modifier.weight(1f))
                        Text(money(state.fareDzd), style = BubuType.priceSm.copy(fontSize = 16.sp, fontWeight = FontWeight.Bold, color = BubuColor.Electric))
                    }
                    Text(stringResource(R.string.gp_cash_note), style = BubuType.bodySm.copy(color = BubuColor.TextSecondary), textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                }
                if (state.paymentError) BubuInlineError(stringResource(R.string.gp_cash_failed))
            }
            Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(top = 8.dp, bottom = 16.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                if (state.paymentConfirmed) {
                    BubuButton(stringResource(R.string.nbr_finish), actions.onHome, trailingIcon = "arrow_forward")
                    StageLink(stringResource(R.string.gs_view_receipt), actions.onReceipt)
                } else {
                    BubuButton(stringResource(R.string.gp_confirm_cash), actions.onConfirmCash, loading = state.payingCash, enabled = !state.offline, trailingIcon = "arrow_forward")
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
        modifier.heightIn(min = 48.dp).clip(shape).background(if (selected) BubuColor.StageDeep else BubuColor.Lavender)
            .pressScale(onClick).semantics { role = Role.RadioButton; this.selected = selected },
        contentAlignment = Alignment.Center,
    ) { Text(text, style = BubuType.bodyLg.copy(color = if (selected) Color.White else BubuColor.StageDeep, fontSize = 15.sp, fontWeight = FontWeight.Bold), maxLines = 2, textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = 6.dp)) }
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
    // stage rating: white page, logo + eyebrow, "Comment était votre trajet ?", electric stars, chips, tint comment box,
    // deep "Envoyer ma note" pill and the "Plus tard" link
    dz.kherja.app.ui.glass.BoardBackground {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(top = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                StageLogo()
                Spacer(Modifier.weight(1f))
                StageEyebrow(stringResource(R.string.stage_ride_done))
            }
            Column(
                Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(top = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                NBAvatar(state.driverName, 64.dp, Modifier.boardStagger(0))
                Column(Modifier.boardStagger(1), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(stringResource(R.string.stage_how_was_trip), style = BubuType.heading.copy(color = BubuColor.Ink), textAlign = TextAlign.Center)
                    Text(listOfNotNull(state.driverName, state.subtitle).joinToString(" · "), style = BubuType.bodySm.copy(color = BubuColor.TextSecondary), textAlign = TextAlign.Center)
                }
                NBPopStars(state.stars, 36.dp, actions.onStars, { stringResource(R.string.gp_rate_n_stars, it) }, Modifier.boardStagger(2))
                androidx.compose.foundation.layout.FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    state.tags.forEach { t ->
                        val sel = t in state.selectedTags
                        dz.kherja.app.ui.glass.BubuChoiceChip(t, sel, { actions.onTag(t) })
                    }
                }
                BubuTextField(state.comment, actions.onComment, placeholder = stringResource(R.string.stage_comment_optional), singleLine = false, minHeight = 100.dp)
                if (state.errorKey != null) BubuInlineError(stringResource(when (state.errorKey) {
                    "rating_no_trip" -> R.string.gp_rating_no_trip
                    "rating_queued" -> R.string.gp_rating_queued
                    "rating_already" -> R.string.gp_rating_already
                    else -> R.string.error_generic
                }))
            }
            Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(top = 8.dp, bottom = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                BubuButton(stringResource(R.string.stage_send_rating), actions.onSubmit, loading = state.submitting, enabled = state.stars in 1..5)
                StageLink(stringResource(R.string.stage_later), actions.onSkip)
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
                Modifier.fillMaxWidth().heightIn(min = 60.dp).clip(shape).background(if (sel) Color(0xFFF3F1EC) else Color.White).border(if (sel) 2.dp else 1.5.dp, if (sel) NBBlue else Color(0xFFE7E4DF), shape)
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
