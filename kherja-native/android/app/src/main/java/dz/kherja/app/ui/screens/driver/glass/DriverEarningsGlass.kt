package dz.kherja.app.ui.screens.driver.glass

import dz.kherja.app.ui.glass.BubuColor
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dz.kherja.app.R
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import dz.kherja.app.ui.glass.motion.BubuEnterItem
import dz.kherja.app.ui.glass.*

/** Navy hero gradient shared by earnings + commission (Stitch: from-dark-navy via-light-primary to-bubu-blue). */
val DriverHeroBrush = Brush.linearGradient(listOf(BubuColor.Navy, BubuColor.BlueDeep, BubuColor.Blue))

// ============================================================================ D51 / D52 / D53 — earnings (Stitch d51_earnings_dashboard)
data class DriverEarningsUi(
    /** 0 = today, 1 = week, 2 = month (GET /drivers/earnings?period=today|week|month). */
    val period: Int = 1,
    val rangeLabel: String? = null,
    val grossDzd: Double = 0.0,
    val commissionDzd: Double = 0.0,
    val netDzd: Double = 0.0,
    val trips: Int = 0,
    val commissionRatePercent: Int? = null,
    val chartValues: List<Float> = emptyList(),
    val chartLabels: List<String> = emptyList(),
    val loading: Boolean = false,
    val error: String? = null,
    val offline: Boolean = false,
    val hasData: Boolean = true,
    /** Commission was estimated from the driver's rate because the server's ledger only holds in-app payments (see EarningsLogic). */
    val commissionEstimated: Boolean = false,
    /** Backend capability `driver_withdrawals`; false hides the entry (never a dead button). */
    val canWithdraw: Boolean = true,
)

data class DriverEarningsActions(
    val onPeriod: (Int) -> Unit = {}, val onRetry: () -> Unit = {}, val onCommission: () -> Unit = {}, val onWithdraw: () -> Unit = {}, val onTransactions: () -> Unit = {},
)

@Composable
fun DriverEarningsContent(s: DriverEarningsUi, a: DriverEarningsActions, bottomInset: Dp = dz.kherja.app.ui.glass.bubuNavClearance()) {
    val loadingNow = s.loading && !s.hasData
    val errorNow = s.error != null && !s.hasData
    dz.kherja.app.ui.glass.BoardBackground {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = bottomInset), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            item {
                // board "Gains": 26 sp title, glass period tabs (violet glass selected), small-caps period, big total, white bar-chart card
                Column(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 20.dp).padding(top = 14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(R.string.gd_earnings_title), style = BubuType.title.copy(fontSize = 26.sp, fontWeight = FontWeight.ExtraBold), modifier = Modifier.weight(1f), maxLines = 1)
                        s.commissionRatePercent?.let { DriverChip(stringResource(R.string.gd_commission_pct, it)) }
                    }
                    BubuSegmentedTabs(listOf(stringResource(R.string.gd_daily), stringResource(R.string.gd_weekly), stringResource(R.string.gd_monthly)), s.period, a.onPeriod)
                    if (!loadingNow && !errorNow) {
                        Column {
                            Text(
                                stringResource(R.string.gd_earnings_for, s.rangeLabel ?: stringResource(when (s.period) { 0 -> R.string.gd_period_today; 2 -> R.string.gd_period_month; else -> R.string.gd_period_week })).uppercase(),
                                style = BubuType.labelSm.copy(color = BubuColor.TextSecondary, letterSpacing = 0.5.sp)
                            )
                            NBAmount(s.netDzd, size = 34.sp, color = BubuColor.TextPrimary)
                            if (s.trips > 0) Text(stringResource(R.string.gd_trips) + " " + s.trips, style = BubuType.bodySm.copy(color = BubuColor.TextSecondary, fontSize = 12.sp))
                        }
                        if (s.trips > 0 && s.chartValues.size > 1) GlassCard(Modifier.fillMaxWidth(), contentPadding = 14.dp) { NBBarChart(s.chartValues, s.chartLabels, height = 120.dp) }
                    }
                }
            }
            item { Box(Modifier.padding(horizontal = 20.dp)) { DriverOfflineStrip(s.offline) } }
            // One stable item holds skeleton / error, so the content de-blurs in when the server answers.
            if (loadingNow) item { Column(Modifier.padding(horizontal = 20.dp).bubuDeblur(true), verticalArrangement = Arrangement.spacedBy(16.dp)) { SkeletonCard(lines = 3); SkeletonCard(lines = 3) } }
            else if (errorNow) item { Box(Modifier.padding(horizontal = 20.dp)) { ErrorState(s.error ?: "", retryText = stringResource(R.string.gd_retry), onRetry = a.onRetry) } }
            else {
                if (s.trips == 0) item { Box(Modifier.padding(horizontal = 20.dp)) { EmptyState(stringResource(R.string.gd_earnings_empty), body = stringResource(R.string.gd_earnings_empty_body)) } }
                else item { BubuEnterItem(1, Modifier.padding(horizontal = 20.dp)) { EarningsBreakdown(s) } }
                item { BubuEnterItem(2, Modifier.padding(horizontal = 20.dp)) { CommissionDueCard(s, a.onCommission) } }
                item {
                    BubuEnterItem(3, Modifier.padding(horizontal = 20.dp)) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            if (s.canWithdraw) NBButton(stringResource(R.string.gd_wallet_withdraw), a.onWithdraw, leadingIcon = "account_balance_wallet")
                            NBButton(stringResource(R.string.gd_transactions), a.onTransactions, style = BubuButtonStyle.Glass, compact = true)
                        }
                    }
                }
            }
        }
    }
}

/** White breakdown card: gross, commission (red), then the NET row on a tinted footer. */
@Composable
private fun EarningsBreakdown(s: DriverEarningsUi) {
    // board: one white card per line
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        BreakdownRow(stringResource(R.string.gd_gross_cash_collected), money(s.grossDzd), BubuColor.TextPrimary, false)
        BreakdownRow(stringResource(R.string.gd_commission_due_label), "− " + money(s.commissionDzd), BubuColor.TextPrimary, false)
        if (s.commissionEstimated && s.commissionRatePercent != null) {
            Text(stringResource(R.string.dv_earnings_estimated, s.commissionRatePercent), style = BubuType.bodySm.copy(color = BubuColor.TextSecondary), modifier = Modifier.padding(horizontal = 8.dp))
        }
        BreakdownRow(stringResource(R.string.gd_net_cash), money(s.netDzd), BubuColor.Navy, false)
    }
}

@Composable
private fun BreakdownRow(label: String, value: String, valueColor: Color, divider: Boolean) {
    @Suppress("UNUSED_VARIABLE") val unused = divider
    val shape = RoundedCornerShape(22.dp)
    Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).bubuShadow(y = 8.dp, blur = 22.dp, shape = shape, color = BubuColor.ShadowNavy, alpha = 0.08f).clip(shape).background(Color.White).padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(label, style = BubuType.body.copy(color = BubuColor.TextSecondary), modifier = Modifier.weight(1f))
        Text(value, style = BubuType.bodyLg.copy(fontWeight = FontWeight.Bold, color = valueColor), maxLines = 1)
    }
}

/** Dark "commission balance" card with the blue Pay pill (opens the commission dashboard). */
@Composable
private fun CommissionDueCard(s: DriverEarningsUi, onOpen: () -> Unit) {
    val shape = RoundedCornerShape(22.dp)
    val due = s.commissionDzd > 0.005
    Row(
        Modifier.fillMaxWidth().bubuShadow(y = 8.dp, blur = 22.dp, shape = shape, color = BubuColor.ShadowNavy, alpha = 0.08f).clip(shape).background(Color.White).pressScale(onOpen).heightIn(min = 92.dp).padding(horizontal = 20.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        BubuOrb("account_balance_wallet", 40.dp)
        Column(Modifier.weight(1f)) {
            Text(stringResource(R.string.gd_commission_balance), style = BubuType.bodyLg.copy(color = BubuColor.Navy, fontWeight = FontWeight.ExtraBold), maxLines = 2)
            Text(money(s.commissionDzd), style = BubuType.body.copy(color = NBPalette.Muted), maxLines = 1)
        }
        if (due) Box(Modifier.heightIn(min = 40.dp).clip(RoundedCornerShape(BubuRadius.Pill)).background(Brush.horizontalGradient(listOf(BubuColor.NavyMid, BubuColor.Navy))).padding(horizontal = 18.dp), contentAlignment = Alignment.Center) {
            Text(stringResource(R.string.cp_h_pay), style = BubuType.label.copy(color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp), maxLines = 1)
        } else BubuIcon("chevron_right", size = 22.dp, tint = NBPalette.Muted, mirror = true)
    }
}

@Composable
fun HeroStat(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier) {
        Text(label, style = BubuType.body.copy(color = BubuColor.Navy.copy(alpha = 0.85f)), maxLines = 1)
        Text(value, style = BubuType.label.copy(color = BubuColor.Navy), maxLines = 1)
    }
}

// ============================================================================ D63 — wallet / withdrawal
data class WithdrawalRow(val id: String, val amountDzd: Double, val method: String, val status: String, val date: String)

data class DriverWithdrawUi(
    val amountText: String = "", val method: String = "bank_transfer", val reference: String = "",
    val rows: List<WithdrawalRow> = emptyList(), val loadingRows: Boolean = false, val rowsError: Boolean = false,
    val submitting: Boolean = false, val errorText: String? = null, val success: Boolean = false, val offline: Boolean = false,
    val amountInvalid: Boolean = false,
)

data class DriverWithdrawActions(
    val onAmount: (String) -> Unit = {}, val onMethod: (String) -> Unit = {}, val onReference: (String) -> Unit = {}, val onSubmit: () -> Unit = {},
    val onBack: () -> Unit = {}, val onRetry: () -> Unit = {}, val onDone: () -> Unit = {},
)

@Composable
fun DriverWithdrawContent(s: DriverWithdrawUi, a: DriverWithdrawActions) {
    NBDriverPage(
        title = stringResource(R.string.gd_wallet_title), onBack = a.onBack, backDescription = stringResource(R.string.gd_back), notice = { DriverOfflineStrip(s.offline) },
        footer = { NBButton(stringResource(R.string.gd_request_withdrawal), a.onSubmit, loading = s.submitting, enabled = s.amountText.isNotBlank() && !s.offline) },
    ) {
        if (s.success) BubuNoticeBanner(stringResource(R.string.gd_withdraw_ok), BubuStatus.Success, icon = "check_circle", actionText = stringResource(R.string.gd_done), onAction = a.onDone)
        WhiteCard {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                BubuTextField(
                    s.amountText, a.onAmount, label = stringResource(R.string.gd_amount_dzd), placeholder = "0", keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    error = if (s.amountInvalid) stringResource(R.string.gd_amount_invalid) else null,
                )
                Text(stringResource(R.string.gd_withdraw_method), style = BubuType.label)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("bank_transfer" to R.string.gd_wm_bank, "ccp" to R.string.gd_wm_ccp, "cash_pickup" to R.string.gd_wm_cash).forEach { (k, r) ->
                        BubuChoiceChip(stringResource(r), s.method == k, { a.onMethod(k) })
                    }
                }
                if (s.method != "cash_pickup") BubuTextField(s.reference, a.onReference, label = stringResource(R.string.gd_account_ref), placeholder = stringResource(R.string.gd_account_ref_hint))
                if (s.errorText != null) BubuInlineError(s.errorText)
            }
        }
        Text(stringResource(R.string.gd_withdraw_history), style = BubuType.section)
        when {
            s.loadingRows -> SkeletonCard()
            s.rowsError -> ErrorState(stringResource(R.string.gd_err_generic), retryText = stringResource(R.string.gd_retry), onRetry = a.onRetry)
            s.rows.isEmpty() -> Text(stringResource(R.string.gd_withdraw_none), style = BubuType.body.copy(color = BubuColor.TextSecondary))
            else -> s.rows.forEachIndexed { i, r ->
                BubuEnterItem(i) { NBListRow(
                    money(r.amountDzd), subtitle = r.date + " • " + methodLabel(r.method), icon = "payments",
                    trailing = { StatusBadge(withdrawStatusText(r.status), when (r.status) { "paid" -> BubuStatus.Success; "rejected" -> BubuStatus.Danger; else -> BubuStatus.Warning }) }
                ) }
            }
        }
    }
}

@Composable
private fun methodLabel(m: String) = stringResource(when (m) { "ccp" -> R.string.gd_wm_ccp; "cash_pickup" -> R.string.gd_wm_cash; else -> R.string.gd_wm_bank })

@Composable
private fun withdrawStatusText(s: String) = stringResource(when (s) { "paid" -> R.string.gd_ws_paid; "rejected" -> R.string.gd_ws_rejected; "processing" -> R.string.gd_ws_processing; else -> R.string.gd_ws_requested })

// ============================================================================ D62 / D69 / D70 / D71 — My Trips (history) + financial transactions
data class HistoryRow(val id: String, val kind: String, val title: String, val subtitle: String, val amountDzd: Double?, val status: String, val commissionDzd: Double?,
    val from: String = "", val to: String = "", val at: String? = null, val ref: String = "")

data class DriverHistoryUi(
    /** 0 all, 1 rides, 2 deliveries, 3 parcels. */
    val filter: Int = 0, val rows: List<HistoryRow> = emptyList(), val loading: Boolean = false, val error: String? = null, val offline: Boolean = false,
    val title: String? = null,
)

data class DriverHistoryActions(val onFilter: (Int) -> Unit = {}, val onOpen: (HistoryRow) -> Unit = {}, val onRetry: () -> Unit = {}, val onBack: (() -> Unit)? = null)

@Composable
fun DriverHistoryContent(s: DriverHistoryUi, a: DriverHistoryActions, bottomInset: Dp = dz.kherja.app.ui.glass.bubuNavClearance()) {
    NBDriverPage(
        title = s.title ?: stringResource(R.string.gd_my_trips), onBack = a.onBack, centered = false, scroll = false, backDescription = stringResource(R.string.gd_back),
        notice = { DriverOfflineStrip(s.offline) },
        header = { NBDarkTabs(listOf(stringResource(R.string.gd_hist_all), stringResource(R.string.gd_hist_rides), stringResource(R.string.gd_hist_deliveries), stringResource(R.string.gd_hist_parcels)), s.filter, a.onFilter) },
    ) {
        Box(Modifier.fillMaxSize().bubuDeblur(s.loading && s.rows.isEmpty())) { when {
            s.loading && s.rows.isEmpty() -> Column(verticalArrangement = Arrangement.spacedBy(12.dp)) { repeat(4) { SkeletonCard() } }
            s.error != null && s.rows.isEmpty() -> ErrorState(s.error, retryText = stringResource(R.string.gd_retry), onRetry = a.onRetry)
            s.rows.isEmpty() -> EmptyState(stringResource(R.string.gd_hist_empty), body = stringResource(R.string.gd_hist_empty_body))
            else -> LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp), contentPadding = PaddingValues(bottom = bottomInset)) {
                items(s.rows, key = { it.kind + it.id }) { r ->
                    val m = dz.kherja.app.ui.glass.motion.bubuMotion()
                    Box(Modifier.animateItem(fadeInSpec = m.fadeInSpec(), placementSpec = m.placementSpec(), fadeOutSpec = m.fadeOutSpec())) {
                    NBListRow(
                        r.title, subtitle = r.subtitle, icon = when (r.kind) { "ride" -> "directions_car"; "parcel" -> "inventory_2"; "food" -> "restaurant"; else -> "local_shipping" },
                        onClick = { a.onOpen(r) },
                        trailing = {
                            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                r.amountDzd?.let { Text(money(it), style = BubuType.priceSm, maxLines = 1) }
                                StatusBadge(historyStatusText(r.status), when (r.status) { "completed", "delivered" -> BubuStatus.Success; "cancelled", "failed" -> BubuStatus.Danger; else -> BubuStatus.Info })
                            }
                        }
                    )
                    }
                }
            }
        } }
    }
}

@Composable
fun historyStatusText(s: String): String = stringResource(when (s) {
    "completed" -> R.string.gd_hs_completed; "delivered" -> R.string.gd_hs_delivered; "cancelled" -> R.string.gd_hs_cancelled; "failed" -> R.string.gd_hs_failed
    else -> R.string.gd_hs_active
})
