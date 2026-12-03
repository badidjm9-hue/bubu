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
import dz.kherja.app.ui.glass.*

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

data class DriverDeliveryActions(val onPrimary: () -> Unit = {}, val onCall: () -> Unit = {}, val onNavigate: () -> Unit = {}, val onBack: () -> Unit = {})

@Composable
fun DriverDeliveryContent(s: DriverDeliveryUi, a: DriverDeliveryActions, liveMap: (@Composable (Modifier) -> Unit)? = null) {
    val parcel = s.kind == RequestKind.PARCEL
    val accent = if (parcel) BubuColor.Blue else BubuColor.Burgundy
    DriverMapSheetScreen(
        mapHeight = 400.dp,
        map = { m -> DriverMapBackdrop(m, routeColor = accent, startColor = BubuColor.Burgundy, endColor = BubuColor.Blue, liveMap = liveMap) },
        topBar = {
            MapTopControls(
                leading = null,
                center = {
                    MapPill(
                        stringResource(if (s.atPickup) R.string.gd_pill_pickup else R.string.gd_pill_dropoff), accent,
                        icon = if (parcel) "inventory_2" else "two_wheeler", modifier = Modifier
                    )
                },
                trailing = { if (s.canCall) GlassIconButton("call", a.onCall, contentDescription = stringResource(R.string.gd_call)) else GlassIconButton("navigation", a.onNavigate, contentDescription = stringResource(R.string.gd_navigate)) },
            )
        },
        sheet = {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                    Text(stringResource(if (s.atPickup) R.string.gd_pickup_at else R.string.gd_delivering_to), style = BubuType.bodySm.copy(color = BubuColor.TextSecondary), modifier = Modifier.weight(1f))
                    if (s.cashDzd != null) DriverChip(stringResource(R.string.gd_fare_cash, money(s.cashDzd)), bg = if (parcel) BubuColor.LightBlue else BubuColor.LightBurgundy, fg = if (parcel) BubuColor.OnLightBlue else BubuColor.OnLightBurgundy)
                }
                Text(if (s.atPickup) s.pickup else s.dropoff, style = BubuType.heading.copy(fontSize = androidx.compose.ui.unit.TextUnit(24f, androidx.compose.ui.unit.TextUnitType.Sp)), maxLines = 2, overflow = TextOverflow.Ellipsis)
                val shape = RoundedCornerShape(BubuRadius.Card)
                Row(
                    Modifier.fillMaxWidth().clip(shape).background(BubuColor.SurfaceLow).border(1.dp, BubuColor.OutlineVariant.copy(alpha = 0.4f), shape).padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(s.itemTitle, style = BubuType.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(listOfNotNull(s.itemLine, s.ref?.let { "#$it" }).joinToString(" • "), style = BubuType.bodySm.copy(color = BubuColor.TextSecondary), maxLines = 2)
                    }
                    StatusBadge(s.statusText, if (s.statusDone) BubuStatus.Success else BubuStatus.Info)
                }
                DriverOfflineStrip(s.offline)
                if (s.errorText != null) BubuInlineError(s.errorText)
            }
            BubuButton(s.primaryText, a.onPrimary, style = if (parcel) BubuButtonStyle.Primary else BubuButtonStyle.Burgundy, loading = s.busy, enabled = !s.offline)
        }
    )
}

// ============================================================================ D49 — PIN-only handover (never a QR)
enum class PinProblem { NONE, WRONG, LOCKED, GENERIC }

data class DriverPinUi(
    val kind: RequestKind = RequestKind.PARCEL, val ref: String? = null, val recipient: String? = null, val area: String? = null,
    val pin: String = "", val problem: PinProblem = PinProblem.NONE, val problemText: String? = null, val busy: Boolean = false, val offline: Boolean = false,
)

data class DriverPinActions(val onPin: (String) -> Unit = {}, val onVerify: () -> Unit = {}, val onBack: () -> Unit = {}, val onSupport: () -> Unit = {})

@Composable
fun DriverPinContent(s: DriverPinUi, a: DriverPinActions) {
    val locked = s.problem == PinProblem.LOCKED
    DriverFormPage(
        title = stringResource(R.string.gd_verify_pin_title), onBack = a.onBack, backDescription = stringResource(R.string.gd_back), notice = { DriverOfflineStrip(s.offline) },
        footer = { BubuButton(stringResource(R.string.gd_verify_pin), a.onVerify, leadingIcon = "verified", enabled = s.pin.length == 4 && !locked && !s.offline, loading = s.busy, height = 52.dp) },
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
        WhiteCard(padding = 20.dp) {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Text(stringResource(R.string.gd_ask_pin), style = BubuType.label, textAlign = TextAlign.Center)
                BubuCodeBoxes(s.pin, a.onPin, error = s.problem == PinProblem.WRONG || locked, enabled = !locked && !s.busy)
                when (s.problem) {
                    PinProblem.WRONG -> BubuInlineError(s.problemText ?: stringResource(R.string.gd_pin_wrong))
                    PinProblem.LOCKED -> {
                        BubuInlineError(stringResource(R.string.gd_pin_locked))
                        BubuTextButton(stringResource(R.string.gd_contact_support), a.onSupport)
                    }
                    PinProblem.GENERIC -> BubuInlineError(s.problemText ?: stringResource(R.string.gd_err_generic))
                    PinProblem.NONE -> Text(stringResource(R.string.gd_pin_backend_note), style = BubuType.body.copy(color = BubuColor.TextSecondary), textAlign = TextAlign.Center)
                }
            }
        }
    }
}

// ============================================================================ D44 / D50 — delivery completed
@Composable
fun DriverDeliveryDoneContent(kind: RequestKind, ref: String?, amountDzd: Double?, cashCollected: Boolean, onHome: () -> Unit) {
    DriverFormPage(title = "", onBack = null, footer = { BubuButton(stringResource(R.string.gd_back_home), onHome, height = 52.dp) }) {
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
