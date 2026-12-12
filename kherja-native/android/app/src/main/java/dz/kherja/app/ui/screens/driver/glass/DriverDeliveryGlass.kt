package dz.kherja.app.ui.screens.driver.glass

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
import dz.kherja.app.R
import dz.kherja.app.data.repository.PinOutcome
import dz.kherja.app.ui.glass.*
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.text.font.FontWeight

// ============================================================================ D41–D43 / D48 — active delivery (food · goods · parcel)
data class DriverDeliveryUi(
    val kind: RequestKind = RequestKind.FOOD,
    val ref: String? = null,
    /** True while the courier still has to collect the order (pickup phase); false once picked up. */
    val atPickup: Boolean = true,
    val pickup: String = "",
    val dropoff: String = "",
    val itemTitle: String = "",
    val itemLine: String? = null,
    val cashDzd: Double? = null,
    val statusText: String = "",
    val statusDone: Boolean = false,
    val primaryText: String = "",
    val busy: Boolean = false,
    val errorText: String? = null,
    val offline: Boolean = false,
    val canCall: Boolean = false,
)

data class DriverDeliveryActions(val onPrimary: () -> Unit = {}, val onCall: () -> Unit = {}, val onNavigate: () -> Unit = {}, val onBack: () -> Unit = {}, val onSos: (() -> Unit)? = null)

@Composable
fun DriverDeliveryContent(s: DriverDeliveryUi, a: DriverDeliveryActions, liveMap: (@Composable (Modifier) -> Unit)? = null) {
    val parcel = s.kind == RequestKind.PARCEL
    val accent = if (parcel) BubuColor.Blue else BubuColor.Burgundy
    DriverMapSheetScreen(
        mapHeight = 460.dp,
        map = { m -> DriverMapBackdrop(m, start = androidx.compose.ui.geometry.Offset(0.20f, 0.74f), end = androidx.compose.ui.geometry.Offset(0.80f, 0.22f), routeColor = BubuColor.BlueSoft, startColor = accent, endColor = BubuColor.Navy, liveMap = liveMap) },
        topBar = {
            MapTopControls(
                leading = a.onSos?.let { sos -> { dz.kherja.app.ui.screens.safety.SosChip(sos) } },
                center = {
                    Row(
                        Modifier.heightIn(min = 44.dp).clip(RoundedCornerShape(BubuRadius.Pill)).background(Color(0xEB13223F)).border(1.dp, Color(0xFF26385F), RoundedCornerShape(BubuRadius.Pill)).padding(horizontal = 14.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        BubuIcon(if (parcel) "inventory_2" else "two_wheeler", size = 18.dp, tint = BubuColor.BlueSoft)
                        Text(stringResource(if (s.atPickup) R.string.gd_pill_pickup else R.string.gd_pill_dropoff), style = BubuType.labelMd.copy(color = Color.White, fontWeight = FontWeight.Bold), maxLines = 2)
                    }
                },
                trailing = { if (s.canCall) DarkRoundButton("call", a.onCall, stringResource(R.string.gd_call)) else DarkRoundButton("navigation", a.onNavigate, stringResource(R.string.gd_navigate)) },
            )
        },
        sheet = {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                Text(stringResource(if (s.atPickup) R.string.gd_pickup_at else R.string.gd_delivering_to), style = BubuType.bodySm.copy(color = BubuColor.TextSecondary), modifier = Modifier.weight(1f))
                if (s.cashDzd != null) DriverChip(stringResource(R.string.gd_fare_cash, money(s.cashDzd)), bg = if (parcel) BubuColor.LightBlue else BubuColor.LightBurgundy, fg = if (parcel) BubuColor.OnLightBlue else BubuColor.OnLightBurgundy)
            }
            Text(if (s.atPickup) s.pickup else s.dropoff, style = BubuType.heading.copy(fontSize = androidx.compose.ui.unit.TextUnit(24f, androidx.compose.ui.unit.TextUnitType.Sp)), maxLines = 3, overflow = TextOverflow.Ellipsis)
            val shape = RoundedCornerShape(22.dp)
            Row(
                Modifier.fillMaxWidth().clip(shape).background(BubuColor.SurfaceLow).padding(16.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Column(Modifier.weight(1f)) {
                    Text(s.itemTitle, style = BubuType.label, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(listOfNotNull(s.itemLine, s.ref?.let { "#$it" }).joinToString(" • "), style = BubuType.bodySm.copy(color = BubuColor.TextSecondary), maxLines = 2)
                }
                StatusBadge(s.statusText, if (s.statusDone) BubuStatus.Success else BubuStatus.Info)
            }
            DriverOfflineStrip(s.offline)
            if (s.errorText != null) BubuInlineError(s.errorText)
        },
        actions = {
            DriverButton(stringResource(if (s.atPickup) R.string.dv_navigate_pickup else R.string.dv_navigate_dropoff), a.onNavigate, style = BubuButtonStyle.Glass, leadingIcon = "navigation", compact = true)
            DriverButton(s.primaryText, a.onPrimary, style = if (parcel) BubuButtonStyle.Primary else BubuButtonStyle.Burgundy, loading = s.busy, enabled = !s.offline, trailingIcon = "arrow_forward")
        }
    )
}

// ============================================================================ D49 — PIN-only handover (never a QR)
enum class PinProblem { NONE, WRONG, LOCKED, GENERIC, EXPIRED, ALREADY_DELIVERED, FORMAT }

/**
 * D49. [pinLength] comes from the order (`pin_length`: 6 new, 4 legacy). [offlineState] = state of a signed offline
 * confirmation for this order (PENDING_SYNC until the server answers; then VERIFIED / WRONG / … per event).
 */
data class DriverPinUi(
    val kind: RequestKind = RequestKind.PARCEL, val ref: String? = null, val recipient: String? = null, val area: String? = null,
    val pin: String = "", val problem: PinProblem = PinProblem.NONE, val problemText: String? = null, val busy: Boolean = false, val offline: Boolean = false,
    val pinLength: Int = 4, val offlineState: dz.kherja.app.data.repository.PinOutcome? = null,
    /** The order did not say how long its PIN is: show [pinLength] boxes but accept 4 (legacy) or 6 digits. */
    val pinFlexible: Boolean = false,
)

data class DriverPinActions(
    val onPin: (String) -> Unit = {}, val onVerify: () -> Unit = {}, val onBack: () -> Unit = {}, val onSupport: () -> Unit = {},
    val onConfirmOffline: () -> Unit = {}, val onHome: () -> Unit = {},
    /** After a rejected offline confirmation: type the PIN again (online confirmation needs no device signature). */
    val onTryAgain: () -> Unit = {},
)

@Composable
fun DriverPinContent(s: DriverPinUi, a: DriverPinActions) {
    val blocked = s.problem == PinProblem.LOCKED || s.problem == PinProblem.EXPIRED || s.problem == PinProblem.ALREADY_DELIVERED
    val complete = if (s.pinFlexible) dz.kherja.app.data.repository.PinLogic.isCompleteFlexible(s.pin) else dz.kherja.app.data.repository.PinLogic.isComplete(s.pin, s.pinLength)
    val stored = s.offlineState != null
    val m = dz.kherja.app.ui.glass.motion.bubuMotion()
    DriverFormPage(
        title = stringResource(R.string.gd_verify_pin_title), onBack = a.onBack, backDescription = stringResource(R.string.gd_back), notice = { DriverOfflineStrip(s.offline && !stored) },
        footer = {
            when {
                stored -> DriverButton(stringResource(R.string.gd_back_home), a.onHome, style = BubuButtonStyle.Glass)
                s.offline -> DriverButton(stringResource(R.string.v2_pin_confirm_offline), a.onConfirmOffline, leadingIcon = "cloud_off", enabled = complete && !blocked, loading = s.busy)
                else -> DriverButton(stringResource(R.string.gd_verify_pin), a.onVerify, leadingIcon = "verified", enabled = complete && !blocked, loading = s.busy)
            }
        },
    ) {
        Spacer(Modifier.height(24.dp))
        WhiteCard(padding = 16.dp) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Box(Modifier.size(56.dp).clip(RoundedCornerShape(BubuRadius.Md)).background(BubuColor.LightBlue), contentAlignment = Alignment.Center) {
                    BubuIcon(if (s.kind == RequestKind.PARCEL) "inventory_2" else "restaurant", size = 30.dp, tint = BubuColor.Blue)
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    DriverChip(stringResource(R.string.gd_pin_only), bg = BubuColor.LightBurgundy, fg = BubuColor.OnLightBurgundy)
                    Text(stringResource(if (s.kind == RequestKind.PARCEL) R.string.gd_parcel_ref else R.string.gd_order_ref, s.ref ?: stringResource(R.string.gd_dash)), style = BubuType.section, maxLines = 1)
                    val sub = listOfNotNull(s.recipient?.let { stringResource(R.string.gd_recipient, it) }, s.area).joinToString(" • ")
                    if (sub.isNotBlank()) Text(sub, style = BubuType.body.copy(color = BubuColor.TextSecondary), maxLines = 1)
                }
            }
        }
        androidx.compose.animation.AnimatedContent(s.offlineState, transitionSpec = m.stateTransform(), label = "pinOffline") { off ->
            if (off != null) OfflinePinStatus(off, a.onSupport, a.onTryAgain)
            else WhiteCard(padding = 20.dp) {
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    Text(stringResource(R.string.v2_pin_ask, s.pinLength), style = BubuType.label, textAlign = TextAlign.Center)
                    BubuCodeBoxes(s.pin, a.onPin, length = s.pinLength, error = s.problem == PinProblem.WRONG || blocked, enabled = !blocked && !s.busy)
                    when (s.problem) {
                        PinProblem.WRONG -> BubuInlineError(s.problemText ?: stringResource(R.string.v2_pin_wrong_plain))
                        PinProblem.LOCKED -> { BubuInlineError(stringResource(R.string.v2_pin_locked)); DriverTextButton(stringResource(R.string.gd_contact_support), a.onSupport) }
                        PinProblem.EXPIRED -> { BubuInlineError(stringResource(R.string.v2_pin_expired)); DriverTextButton(stringResource(R.string.gd_contact_support), a.onSupport) }
                        PinProblem.ALREADY_DELIVERED -> BubuInlineError(stringResource(R.string.v2_pin_already))
                        PinProblem.FORMAT -> BubuInlineError(stringResource(R.string.v2_pin_format, s.pinLength))
                        PinProblem.GENERIC -> BubuInlineError(s.problemText ?: stringResource(R.string.gd_err_generic))
                        PinProblem.NONE -> Text(
                            stringResource(if (s.offline) R.string.v2_pin_offline_hint else R.string.gd_pin_backend_note),
                            style = BubuType.body.copy(color = BubuColor.TextSecondary), textAlign = TextAlign.Center
                        )
                    }
                    if (s.pinLength == 4 && !s.pinFlexible) DriverChip(stringResource(R.string.v2_pin_digits_legacy))
                }
            }
        }
    }
}

/** Offline confirmation status — PENDING_SYNC is "Confirmed offline — waiting for sync", NEVER "Delivered". */
@Composable
private fun OfflinePinStatus(state: dz.kherja.app.data.repository.PinOutcome, onSupport: () -> Unit, onTryAgain: () -> Unit) {
    val (icon, title, body, tone) = when (state) {
        PinOutcome.VERIFIED -> PinQuad("check_circle", stringResource(R.string.v2_pin_sync_verified), null, BubuTone.Success)
        PinOutcome.WRONG -> PinQuad("error", stringResource(R.string.v2_pin_sync_rejected_pin), null, BubuTone.Danger)
        PinOutcome.REJECTED_SIGNATURE -> PinQuad("gpp_maybe", stringResource(R.string.v2_pin_sync_rejected_sig), null, BubuTone.Danger)
        PinOutcome.DUPLICATE -> PinQuad("done_all", stringResource(R.string.v2_pin_sync_duplicate), null, BubuTone.Info)
        PinOutcome.EXPIRED -> PinQuad("timer", stringResource(R.string.v2_pin_sync_expired), null, BubuTone.Danger)
        PinOutcome.LOCKED -> PinQuad("lock", stringResource(R.string.v2_pin_sync_locked), null, BubuTone.Danger)
        PinOutcome.INVALID -> PinQuad("error", stringResource(R.string.v2_pin_sync_invalid), null, BubuTone.Danger)
        else -> PinQuad("cloud_off", stringResource(R.string.v2_pin_offline_title), stringResource(R.string.v2_pin_offline_body), BubuTone.Warning)
    }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        DriverStatusHero(icon, title, body = body, tone = tone)
        if (state.canRetryOnline) DriverButton(stringResource(R.string.v2_pin_try_again), onTryAgain, compact = true)
        if (state.isRejectedAfterSync) DriverTextButton(stringResource(R.string.gd_contact_support), onSupport, modifier = Modifier.fillMaxWidth())
    }
}

private data class PinQuad(val a: String, val b: String, val c: String?, val d: BubuTone)

// ============================================================================ D44 / D50 — delivery completed
@Composable
fun DriverDeliveryDoneContent(kind: RequestKind, ref: String?, amountDzd: Double?, cashCollected: Boolean, onHome: () -> Unit) {
    DriverFormPage(title = "", onBack = null, footer = { DriverButton(stringResource(R.string.gd_back_home), onHome) }) {
        Spacer(Modifier.height(48.dp))
        DriverStatusHero(
            "check_circle", stringResource(if (kind == RequestKind.PARCEL) R.string.gd_parcel_done else R.string.gd_delivery_done),
            body = ref?.let { "#$it" }, tone = BubuTone.Success
        )
        if (amountDzd != null) WhiteCard {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (cashCollected) DriverChip(stringResource(R.string.gd_collect_cash))
                Text(money(amountDzd), style = BubuType.displayLg)
                Text(stringResource(if (cashCollected) R.string.gd_cash_handover else R.string.gd_fee_credited), style = BubuType.body.copy(color = BubuColor.TextSecondary), textAlign = TextAlign.Center)
            }
        }
    }
}
