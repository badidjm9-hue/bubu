package dz.kherja.app.ui.screens.driver.glass

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import dz.kherja.app.R
import dz.kherja.app.ui.glass.*

// ============================================================================ D51 / D52 / D53 — earnings (today / week / month)
data class EarningsBar(val label: String, val value: Float)
data class EarningsState(
    val period: Int = 1, // 0 today, 1 week, 2 month
    val loading: Boolean = false, val error: Boolean = false, val offline: Boolean = false,
    val grossDzd: Double = 0.0, val commissionDzd: Double = 0.0, val netDzd: Double = 0.0, val trips: Int = 0, val bars: List<EarningsBar> = emptyList(),
)
data class EarningsActions(
    val onPeriod: (Int) -> Unit = {}, val onRetry: () -> Unit = {}, val onCommission: () -> Unit = {}, val onWallet: () -> Unit = {},
    val onTransactions: () -> Unit = {}, val onBack: (() -> Unit)? = null,
)

@Composable
fun DriverEarningsContent(s: EarningsState, a: EarningsActions, bottomInset: androidx.compose.ui.unit.Dp = 0.dp) {
    BubuPage(stringResource(R.string.gd_earnings_title), onBack = a.onBack, backDescription = stringResource(R.string.gd_back), subtitle = stringResource(R.string.gd_earnings_sub)) {
        BubuSegmentedTabs(listOf(stringResource(R.string.gd_period_today), stringResource(R.string.gd_period_week), stringResource(R.string.gd_period_month)), s.period, a.onPeriod)
        DriverOfflineStrip(s.offline)
        when {
            s.loading -> { SkeletonCard(lines = 3); SkeletonCard(lines = 4) }
            s.error -> ErrorState(stringResource(R.string.gd_load_failed), retryText = stringResource(R.string.gd_retry), onRetry = a.onRetry)
            else -> {
                BubuBalanceCard(stringResource(R.string.gd_net_earnings), money(s.netDzd))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    BubuStatCard(stringResource(R.string.gd_gross), money(s.grossDzd), Modifier.weight(1f), icon = "earnings")
                    BubuStatCard(stringResource(R.string.gd_commission), money(s.commissionDzd), Modifier.weight(1f), icon = "commission")
                }
                BubuStatCard(stringResource(R.string.gd_trips_count), s.trips.toString(), Modifier.fillMaxWidth(), icon = "completed_ride")
                if (s.bars.isNotEmpty()) {
                    SectionHeader(stringResource(R.string.gd_chart_title))
                    GlassCard(Modifier.fillMaxWidth(), contentPadding = 16.dp) { BubuBarChart(s.bars.map { it.value }, s.bars.map { it.label }) }
                } else EmptyState(stringResource(R.string.gd_earnings_empty), body = stringResource(R.string.gd_earnings_empty_body))
                GlassListRow(stringResource(R.string.gd_commission_title), subtitle = stringResource(R.string.gd_commission_row_sub), icon = "commissions", onClick = a.onCommission, showChevron = true)
                GlassListRow(stringResource(R.string.gd_wallet_title), subtitle = stringResource(R.string.gd_wallet_row_sub), icon = "wallet", onClick = a.onWallet, showChevron = true)
                GlassListRow(stringResource(R.string.gd_transactions_title), subtitle = stringResource(R.string.gd_transactions_row_sub), icon = "receipt", onClick = a.onTransactions, showChevron = true)
            }
        }
    }
}

// ============================================================================ D62 — financial transactions (from GET /drivers/history: amount + commission per job)
data class TransactionRowUi(val title: String, val date: String, val amountDzd: Double?, val commissionDzd: Double?, val icon: String)
data class TransactionsState(val loading: Boolean = false, val error: Boolean = false, val rows: List<TransactionRowUi> = emptyList(), val offline: Boolean = false)
data class TransactionsActions(val onBack: () -> Unit = {}, val onRetry: () -> Unit = {})

@Composable
fun DriverTransactionsContent(s: TransactionsState, a: TransactionsActions) {
    BubuPage(stringResource(R.string.gd_transactions_title), onBack = a.onBack, backDescription = stringResource(R.string.gd_back), subtitle = stringResource(R.string.gd_transactions_sub)) {
        DriverOfflineStrip(s.offline)
        when {
            s.loading -> { SkeletonCard(lines = 2); SkeletonCard(lines = 2) }
            s.error -> ErrorState(stringResource(R.string.gd_load_failed), retryText = stringResource(R.string.gd_retry), onRetry = a.onRetry)
            s.rows.isEmpty() -> EmptyState(stringResource(R.string.gd_transactions_empty), body = stringResource(R.string.gd_transactions_empty_body))
            else -> s.rows.forEach { r ->
                GlassListRow(
                    r.title, subtitle = listOfNotNull(r.date, r.commissionDzd?.let { stringResource(R.string.gd_commission_x, money(it)) }).joinToString(" · "), icon = r.icon,
                    trailing = { if (r.amountDzd != null) AmountPill("+" + money(r.amountDzd), positive = true) }
                )
            }
        }
    }
}

// ============================================================================ D63 / X11 — wallet & withdrawal
data class WithdrawalRowUi(val amountDzd: Double, val method: String, val status: String, val date: String)
data class WalletState(
    val netWeekDzd: Double? = null, val loading: Boolean = false, val error: Boolean = false, val offline: Boolean = false,
    val withdrawals: List<WithdrawalRowUi> = emptyList(), val amountText: String = "", val method: String = "ccp", val account: String = "",
    val busy: Boolean = false, val success: Boolean = false, val formError: String? = null,
)
data class WalletActions(
    val onBack: () -> Unit = {}, val onAmount: (String) -> Unit = {}, val onMethod: (String) -> Unit = {}, val onAccount: (String) -> Unit = {},
    val onSubmit: () -> Unit = {}, val onRetry: () -> Unit = {}, val onDismissSuccess: () -> Unit = {},
)

@Composable
private fun withdrawMethodName(m: String) = stringResource(when (m) { "bank_transfer" -> R.string.gd_wd_bank; "cash_pickup" -> R.string.gd_wd_cash; else -> R.string.gd_wd_ccp })

@Composable
fun DriverWalletContent(s: WalletState, a: WalletActions) {
    val amount = s.amountText.toDoubleOrNull()
    BubuPage(
        stringResource(R.string.gd_wallet_title), onBack = a.onBack, backDescription = stringResource(R.string.gd_back), subtitle = stringResource(R.string.gd_wallet_sub),
        footer = { BubuButton(stringResource(R.string.gd_request_withdrawal), a.onSubmit, loading = s.busy, enabled = amount != null && amount > 0 && !s.offline, leadingIcon = "wallet") }
    ) {
        DriverOfflineStrip(s.offline)
        if (s.success) BubuNoticeBanner(stringResource(R.string.gd_withdraw_done), BubuStatus.Success, icon = "success_circle", actionText = stringResource(R.string.gd_ok), onAction = a.onDismissSuccess)
        BubuBalanceCard(stringResource(R.string.gd_net_week), if (s.netWeekDzd != null) money(s.netWeekDzd) else stringResource(R.string.gd_dash))
        SectionHeader(stringResource(R.string.gd_new_withdrawal))
        BubuTextField(s.amountText, { a.onAmount(it.filter(Char::isDigit)) }, label = stringResource(R.string.gd_amount_dzd), leadingIcon = "cash", keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
        androidx.compose.foundation.layout.Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("ccp", "bank_transfer", "cash_pickup").forEach { m -> BubuChoiceChip(withdrawMethodName(m), s.method == m, { a.onMethod(m) }) }
        }
        if (s.method != "cash_pickup") BubuTextField(s.account, a.onAccount, label = stringResource(R.string.gd_account_ref), leadingIcon = "payment")
        if (s.formError != null) BubuInlineError(s.formError)
        BubuNoticeBanner(stringResource(R.string.gd_withdraw_note), BubuStatus.Info, icon = "info")
        SectionHeader(stringResource(R.string.gd_withdrawals))
        when {
            s.loading -> SkeletonCard(lines = 2)
            s.error -> ErrorState(stringResource(R.string.gd_load_failed), retryText = stringResource(R.string.gd_retry), onRetry = a.onRetry)
            s.withdrawals.isEmpty() -> Text(stringResource(R.string.gd_withdrawals_empty), style = BubuType.bodySm)
            else -> s.withdrawals.forEach { w ->
                GlassListRow(withdrawMethodName(w.method), subtitle = w.date, icon = "cash", trailing = {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        StatusBadge(w.status, if (w.status == "paid") BubuStatus.Success else if (w.status == "rejected") BubuStatus.Danger else BubuStatus.Warning)
                        AmountPill(money(w.amountDzd), positive = false)
                    }
                })
            }
        }
    }
}

// ============================================================================ D69 / D70 / D71 — My Trips (history)
data class HistoryRowUi(val id: String, val kind: String, val title: String, val subtitle: String, val date: String, val amountDzd: Double?, val status: String)
data class HistoryState(val tab: Int = 0, val loading: Boolean = false, val error: Boolean = false, val rows: List<HistoryRowUi> = emptyList(), val offline: Boolean = false)
data class HistoryActions(val onTab: (Int) -> Unit = {}, val onRetry: () -> Unit = {}, val onOpen: (HistoryRowUi) -> Unit = {})

@Composable
fun DriverHistoryContent(s: HistoryState, a: HistoryActions) {
    BubuPage(stringResource(R.string.gd_trips_title), subtitle = stringResource(R.string.gd_trips_sub)) {
        BubuSegmentedTabs(listOf(stringResource(R.string.gd_tab_all), stringResource(R.string.gd_tab_rides), stringResource(R.string.gd_tab_deliveries), stringResource(R.string.gd_tab_parcels)), s.tab, a.onTab)
        DriverOfflineStrip(s.offline)
        when {
            s.loading -> { SkeletonCard(lines = 2); SkeletonCard(lines = 2); SkeletonCard(lines = 2) }
            s.error -> ErrorState(stringResource(R.string.gd_load_failed), retryText = stringResource(R.string.gd_retry), onRetry = a.onRetry)
            s.rows.isEmpty() -> EmptyState(stringResource(R.string.gd_history_empty), body = stringResource(R.string.gd_history_empty_body))
            else -> s.rows.forEach { r ->
                GlassListRow(
                    r.title, subtitle = listOf(r.subtitle, r.date).filter { it.isNotBlank() }.joinToString(" · "),
                    icon = when (r.kind) { "parcel" -> "parcel"; "goods" -> "goods_delivery"; "food" -> "food_delivery"; else -> "completed_ride" },
                    trailing = {
                        androidx.compose.foundation.layout.Column(horizontalAlignment = Alignment.End) {
                            if (r.amountDzd != null) Text(money(r.amountDzd), style = BubuType.priceSm)
                            StatusBadge(stringResource(if (r.status == "cancelled") R.string.gd_status_cancelled else R.string.gd_status_done), if (r.status == "cancelled") BubuStatus.Danger else BubuStatus.Success)
                        }
                    }
                )
            }
        }
    }
}
