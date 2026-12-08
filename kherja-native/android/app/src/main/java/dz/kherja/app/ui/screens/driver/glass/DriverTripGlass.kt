package dz.kherja.app.ui.screens.driver.glass

import dz.kherja.app.ui.glass.BubuColor
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dz.kherja.app.R
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import dz.kherja.app.ui.glass.*

// ============================================================================ D30–D34 — ride lifecycle (to pickup · at pickup · in progress)
enum class TripStage { TO_PICKUP, AT_PICKUP, IN_PROGRESS }

data class DriverTripUi(
    val stage: TripStage = TripStage.TO_PICKUP,
    val passengerName: String = "",
    val pickup: String = "",
    val dropoff: String = "",
    val fareDzd: Double = 0.0,
    val etaMin: Int? = null,
    val distanceKm: Double? = null,
    val elapsed: String? = null,
    val busy: Boolean = false,
    val errorText: String? = null,
    val offline: Boolean = false,
    val confirmComplete: Boolean = false,
    val confirmCancel: Boolean = false,
    val canCall: Boolean = false,
    /** Ride is paid in cash (the driver collects the fare). False = paid in the app. */
    val cash: Boolean = true,
)

data class DriverTripActions(
    val onPrimary: () -> Unit = {}, val onCancel: () -> Unit = {}, val onConfirmCancel: () -> Unit = {}, val onDismiss: () -> Unit = {},
    val onConfirmComplete: () -> Unit = {}, val onNavigate: () -> Unit = {}, val onCall: () -> Unit = {}, val onBack: () -> Unit = {},
    /** d33 red SOS chip (CONTRACTS_V2 §2); null hides it. */
    val onSos: (() -> Unit)? = null,
)

@Composable
fun DriverTripContent(state: DriverTripUi, actions: DriverTripActions, liveMap: (@Composable (Modifier) -> Unit)? = null) {
    val active = state.stage == TripStage.IN_PROGRESS
    DriverMapSheetScreen(
        mapHeight = 360.dp,
        map = { m ->
            DriverMapBackdrop(
                m, routeColor = if (active) BubuColor.Burgundy else BubuColor.Blue,
                startColor = BubuColor.Blue, endColor = if (active) BubuColor.Burgundy else BubuColor.Success, liveMap = liveMap
            )
        },
        topBar = {
            if (active) MapTopControls(
                leading = actions.onSos?.let { sos -> { dz.kherja.app.ui.screens.safety.SosChip(sos) } },
                center = { MapPill(stringResource(R.string.gd_trip_active, state.etaMin?.let { stringResource(R.string.gd_min_left, it) } ?: stringResource(R.string.gd_dash)), BubuColor.Navy, dot = true) },
                trailing = { GlassIconButton("navigation", actions.onNavigate, size = DriverTouchMin, contentDescription = stringResource(R.string.dv_navigate_dropoff)) },
            ) else NavBanner(
                stringResource(if (state.stage == TripStage.TO_PICKUP) R.string.gd_nav_to_pickup else R.string.gd_nav_at_pickup), state.pickup, actions.onNavigate
            )
        },
        sheet = {
            TripStepper(state.stage)
            if (active) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                    Text(stringResource(R.string.dv_label_dropoff), style = BubuType.bodySm.copy(color = BubuColor.TextSecondary), modifier = Modifier.weight(1f))
                }
                Text(state.dropoff, style = BubuType.heading.copy(fontSize = 24.sp), maxLines = 3, overflow = TextOverflow.Ellipsis)
                FareBlock(state)
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(BubuRadius.Card)).background(BubuColor.SurfaceLow).border(1.dp, BubuColor.OutlineVariant.copy(alpha = 0.4f), RoundedCornerShape(BubuRadius.Card)).padding(16.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    Stat3(stringResource(R.string.gd_elapsed), state.elapsed ?: stringResource(R.string.gd_dash))
                    Stat3(stringResource(R.string.gd_distance), state.distanceKm?.let { BubuFormat.distanceKm(it, bubuLang()) } ?: stringResource(R.string.gd_dash))
                    Stat3(stringResource(R.string.gd_passenger), state.passengerName.split(" ").let { p -> if (p.size > 1) p[0] + " " + p[1].first() + "." else p[0] }.ifBlank { stringResource(R.string.gd_dash) })
                }
            } else {
                Text(stringResource(if (state.stage == TripStage.TO_PICKUP) R.string.gd_heading_pickup else R.string.gd_waiting_pickup), style = BubuType.heading, maxLines = 2)
                val eta = listOfNotNull(state.etaMin?.let { stringResource(R.string.gd_min_short, it) }, state.distanceKm?.let { stringResource(R.string.gd_km_away, BubuFormat.distanceKm(it, bubuLang())) }).joinToString(" • ")
                if (eta.isNotBlank()) DriverChip(eta)
                FareBlock(state)
                PassengerRow(state, actions)
            }
            DriverOfflineStrip(state.offline)
            if (state.errorText != null) BubuInlineError(state.errorText)
        },
        actions = {
            // ONE primary action per stage: Arrived -> Start -> Complete. Navigate is secondary, Cancel only before the ride starts.
            DriverButton(
                stringResource(if (active) R.string.dv_navigate_dropoff else R.string.dv_navigate_pickup), actions.onNavigate,
                style = BubuButtonStyle.Glass, leadingIcon = "navigation", compact = true
            )
            DriverButton(
                stringResource(when (state.stage) { TripStage.TO_PICKUP -> R.string.gd_arrived_pickup; TripStage.AT_PICKUP -> R.string.gd_start_ride; TripStage.IN_PROGRESS -> R.string.gd_complete_ride }),
                actions.onPrimary, loading = state.busy
            )
            if (!active) DriverTextButton(stringResource(R.string.gd_cancel_ride), actions.onCancel, Modifier.align(Alignment.CenterHorizontally), color = BubuColor.Burgundy)
        }
    )
    if (state.confirmComplete) BubuDialog(
        stringResource(R.string.gd_complete_confirm_title), actions.onDismiss, message = stringResource(R.string.gd_complete_confirm_body, money(state.fareDzd)), icon = "check_circle",
        confirmText = stringResource(R.string.gd_complete_ride), onConfirm = actions.onConfirmComplete, dismissText = stringResource(R.string.gd_not_yet)
    )
    if (state.confirmCancel) BubuDialog(
        stringResource(R.string.gd_cancel_confirm_title), actions.onDismiss, message = stringResource(R.string.gd_cancel_confirm_body), icon = "warning", destructive = true,
        confirmText = stringResource(R.string.gd_cancel_ride), onConfirm = actions.onConfirmCancel, dismissText = stringResource(R.string.gd_keep_ride)
    )
}

/** The fare the driver is owed, large, with plain words about HOW it is paid (cash vs in-app). */
@Composable
private fun FareBlock(s: DriverTripUi) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(Modifier.weight(1f)) {
            Text(stringResource(if (s.cash) R.string.gd_cash_fare else R.string.dv_fare_plain), style = BubuType.bodySm.copy(color = BubuColor.TextSecondary), maxLines = 1)
            if (!s.cash) Text(stringResource(R.string.dv_paid_in_app), style = BubuType.bodySm.copy(color = BubuColor.TextSecondary), maxLines = 3)
        }
        Text(money(s.fareDzd), style = BubuType.display.copy(color = BubuColor.Blue), maxLines = 1)
    }
}

/** Three plain steps — Go to pickup · Passenger · Ride — so the driver always knows where they are. Not colour-only: the current step is bold and filled. */
@Composable
fun TripStepper(stage: TripStage, modifier: Modifier = Modifier) {
    val idx = stage.ordinal
    val labels = listOf(R.string.dv_step_pickup, R.string.dv_step_passenger, R.string.dv_step_ride)
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        labels.forEachIndexed { i, res ->
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(Modifier.fillMaxWidth().height(6.dp).clip(CircleShape).background(if (i <= idx) BubuColor.Blue else BubuColor.Blue.copy(alpha = 0.15f)))
                Text(stringResource(res), style = (if (i == idx) BubuType.label else BubuType.bodySm).copy(color = if (i == idx) BubuColor.Navy else BubuColor.TextSecondary), maxLines = 2)
            }
        }
    }
}

@Composable
private fun Stat3(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, style = BubuType.bodySm.copy(color = BubuColor.TextSecondary), maxLines = 1)
        Text(value, style = BubuType.label, maxLines = 1)
    }
}

@Composable
private fun NavBanner(title: String, subtitle: String, onClick: () -> Unit) {
    val shape = RoundedCornerShape(BubuRadius.Card)
    Row(
        Modifier.fillMaxWidth().bubuShadow(y = 12.dp, blur = 28.dp, shape = shape, color = BubuColor.ShadowNavy, alpha = 0.25f).clip(shape)
            .background(BubuColor.NavyMid).border(1.dp, BubuColor.Hairline.copy(alpha = 0.1f), shape).pressScale(onClick).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(Modifier.size(48.dp).clip(RoundedCornerShape(BubuRadius.Md)).background(BubuColor.Blue), contentAlignment = Alignment.Center) { BubuIcon("turn_right", size = 26.dp, tint = Color.White) }
        Column(Modifier.weight(1f)) {
            Text(title, style = BubuType.section.copy(color = Color.White), maxLines = 1)
            Text(subtitle, style = BubuType.body.copy(color = Color.White.copy(alpha = 0.8f)), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun PassengerRow(s: DriverTripUi, a: DriverTripActions) {
    val shape = RoundedCornerShape(BubuRadius.Card)
    val callDesc = stringResource(R.string.dv_call_passenger)
    Row(
        Modifier.fillMaxWidth().clip(shape).background(BubuColor.SurfaceLow).border(1.dp, BubuColor.OutlineVariant.copy(alpha = 0.4f), shape).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(Modifier.size(44.dp).clip(CircleShape).background(BubuColor.Card), contentAlignment = Alignment.Center) { Text(initialsOf(s.passengerName), style = BubuType.label.copy(color = BubuColor.Blue)) }
        Column(Modifier.weight(1f)) {
            Text(s.passengerName.ifBlank { stringResource(R.string.gd_passenger) }, style = BubuType.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(s.pickup, style = BubuType.bodySm.copy(color = BubuColor.TextSecondary), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (s.canCall) Box(Modifier.size(DriverTouchMin).clip(CircleShape).background(BubuColor.SuccessSoft).pressScale(a.onCall).semantics { role = Role.Button; contentDescription = callDesc }, contentAlignment = Alignment.Center) { BubuIcon("call", size = 20.dp, tint = BubuColor.OnSuccessSoft) }
    }
}

// ============================================================================ D35 / D36 — ride completed + summary
data class DriverCompletedUi(
    val from: String = "", val to: String = "", val ref: String? = null,
    val fareDzd: Double = 0.0, val distanceKm: Double? = null, val durationMin: Int? = null,
    /** Commission rate (fraction) from GET /drivers/commission; null hides the breakdown. */
    val commissionRate: Double? = null, val commissionDzd: Double? = null,
    val passengerName: String? = null, val stars: Int = 0, val ratingSent: Boolean = false, val ratingError: String? = null, val ratingBusy: Boolean = false,
    val tripId: String? = null, val cash: Boolean = true, val summary: Boolean = false, val status: String? = null, val dateText: String? = null, val loading: Boolean = false, val error: String? = null,
)

data class DriverCompletedActions(val onHome: () -> Unit = {}, val onRate: (Int) -> Unit = {}, val onBack: () -> Unit = {}, val onRetry: () -> Unit = {})

@Composable
fun DriverCompletedContent(s: DriverCompletedUi, a: DriverCompletedActions) {
    DriverFormPage(
        title = if (s.summary) stringResource(R.string.gd_ride_summary) else "", onBack = if (s.summary) a.onBack else null, backDescription = stringResource(R.string.gd_back),
        footer = { DriverButton(stringResource(if (s.summary) R.string.gd_back else R.string.gd_back_home), if (s.summary) a.onBack else a.onHome) },
    ) {
        if (s.loading) { SkeletonCard(lines = 3); SkeletonCard(lines = 3); return@DriverFormPage }
        if (s.error != null) { ErrorState(s.error, retryText = stringResource(R.string.gd_retry), onRetry = a.onRetry); return@DriverFormPage }
        Column(Modifier.fillMaxWidth().padding(top = if (s.summary) 0.dp else 16.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.size(64.dp).clip(CircleShape).background(BubuColor.SuccessSoft), contentAlignment = Alignment.Center) { BubuIcon("check_circle", size = 36.dp, tint = BubuColor.OnSuccessSoft, filled = true) }
            Text(stringResource(if (s.status == "cancelled") R.string.gd_ride_cancelled else R.string.gd_ride_completed), style = BubuType.title)
            Text(listOfNotNull("${s.from} → ${s.to}".takeIf { s.from.isNotBlank() }, s.ref?.let { "#$it" }).joinToString(" • "), style = BubuType.body.copy(color = BubuColor.TextSecondary), textAlign = TextAlign.Center)
            if (s.dateText != null) Text(s.dateText, style = BubuType.bodySm)
        }
        Spacer(Modifier.height(if (s.summary) 0.dp else 32.dp))
        WhiteCard {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                DriverChip(stringResource(if (s.cash) R.string.gd_collect_cash else R.string.dv_paid_in_app))
                Text(money(s.fareDzd), style = BubuType.displayLg)
                val meta = listOfNotNull(stringResource(R.string.gd_agreed_fare), s.distanceKm?.let { BubuFormat.distanceKm(it, bubuLang()) }, s.durationMin?.let { stringResource(R.string.gd_min_short, it) }).joinToString(" • ")
                Text(meta, style = BubuType.body.copy(color = BubuColor.TextSecondary))
            }
        }
        if (s.commissionRate != null) WhiteCard {
            val c = s.commissionDzd ?: (s.fareDzd * s.commissionRate)
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                LabeledAmountRow(stringResource(R.string.gd_gross_cash), money(s.fareDzd))
                LabeledAmountRow(stringResource(R.string.gd_weekly_commission_pct, Math.round(s.commissionRate * 100).toInt()), "-" + money(c), valueColor = BubuColor.Burgundy)
                Box(Modifier.fillMaxWidth().height(1.dp).background(BubuColor.OutlineVariant.copy(alpha = 0.5f)))
                LabeledAmountRow(stringResource(R.string.gd_net_earnings), money(s.fareDzd - c), valueColor = BubuColor.Success, labelColor = BubuColor.Navy, bold = true)
            }
        }
        if (!s.summary && s.passengerName != null) WhiteCard(padding = 16.dp) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(Modifier.size(44.dp).clip(CircleShape).background(BubuColor.LightBlue), contentAlignment = Alignment.Center) { Text(initialsOf(s.passengerName), style = BubuType.label.copy(color = BubuColor.Blue)) }
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.gd_rate_passenger, s.passengerName), style = BubuType.label, maxLines = 1)
                    Text(stringResource(if (s.ratingSent) R.string.gd_rating_thanks else R.string.gd_tap_stars), style = BubuType.bodySm)
                }
            }
            Spacer(Modifier.height(8.dp))
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { BubuStarRating(s.stars, if (s.ratingSent || s.ratingBusy) null else s.let { { n -> a.onRate(n) } }, size = 40.dp) }
            if (s.ratingError != null) BubuInlineError(s.ratingError)
        }
    }
}
