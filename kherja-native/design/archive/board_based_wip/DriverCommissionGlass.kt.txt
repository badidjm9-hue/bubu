package dz.kherja.app.ui.screens.driver.glass

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dz.kherja.app.R
import dz.kherja.app.data.model.CommissionLogic
import dz.kherja.app.data.model.CommissionPaymentMethodInfo
import dz.kherja.app.data.model.CommissionState
import dz.kherja.app.ui.glass.*

// ============================================================================ D54 / D58 / D59 / D60 — commission dashboard (all states from API data)
data class CommissionDashboardState(
    val loading: Boolean = false, val error: Boolean = false, val offline: Boolean = false,
    val state: CommissionState = CommissionState.NONE,
    val outstandingDzd: Double = 0.0, val overdueDzd: Double = 0.0, val pendingReviewDzd: Double = 0.0, val nextDueDate: String? = null,
    val blockedSince: String? = null, val ratePercent: Int = 0, val weekJobs: Int = 0, val weekGrossDzd: Double = 0.0, val weekAccruedDzd: Double = 0.0,
    val totalPaidDzd: Double = 0.0, val rejectionReason: String? = null, val lastPaymentDzd: Double? = null, val payableMethods: Boolean = true,
)
data class CommissionDashboardActions(
    val onBack: () -> Unit = {}, val onPay: () -> Unit = {}, val onHistory: () -> Unit = {}, val onRetry: () -> Unit = {}, val onSupport: () -> Unit = {},
)

@Composable
fun DriverCommissionDashboardContent(s: CommissionDashboardState, a: CommissionDashboardActions) {
    BubuPage(stringResource(R.string.gd_commission_title), onBack = a.onBack, backDescription = stringResource(R.string.gd_back), subtitle = stringResource(R.string.gd_commission_sub), trailingIcon = "history", onTrailing = a.onHistory) {
        DriverOfflineStrip(s.offline)
        when {
            s.loading -> { SkeletonCard(lines = 3); SkeletonCard(lines = 3) }
            s.error -> ErrorState(stringResource(R.string.gd_load_failed), retryText = stringResource(R.string.gd_retry), onRetry = a.onRetry)
            else -> {
                when (s.state) {
                    CommissionState.OVERDUE -> {
                        BubuStatusHero("payment_due", stringResource(R.string.gd_overdue_title), body = stringResource(R.string.gd_overdue_body), tone = BubuTone.Danger)
                        BubuNoticeBanner(stringResource(R.string.gd_overdue_amount, money(s.overdueDzd)), BubuStatus.Danger, icon = "warning")
                        if (s.blockedSince != null) BubuInfoRowCard(stringResource(R.string.gd_overdue_since), isoDate(s.blockedSince))
                    }
                    CommissionState.DUE, CommissionState.REJECTED -> {
                        BubuBalanceCard(stringResource(R.string.gd_outstanding), money(s.outstandingDzd))
                        if (s.state == CommissionState.REJECTED) BubuNoticeBanner(stringResource(R.string.gd_payment_rejected_reason, s.rejectionReason ?: stringResource(R.string.gd_no_reason)), BubuStatus.Danger, icon = "rejected_doc")
                        if (s.nextDueDate != null) BubuInfoRowCard(stringResource(R.string.gd_due_by), isoDate(s.nextDueDate))
                    }
                    CommissionState.PENDING_REVIEW -> {
                        BubuStatusHero("pending_review", stringResource(R.string.gd_pending_title), body = stringResource(R.string.gd_pending_body, money(s.pendingReviewDzd)), tone = BubuTone.Warning)
                    }
                    CommissionState.SETTLED -> BubuStatusHero("payment_confirmed", stringResource(R.string.gd_settled_title), body = stringResource(R.string.gd_settled_body), tone = BubuTone.Success)
                    CommissionState.NONE -> BubuStatusHero("commission", stringResource(R.string.gd_none_title), body = stringResource(R.string.gd_none_body), tone = BubuTone.Success)
                }
                if ((s.state == CommissionState.DUE || s.state == CommissionState.OVERDUE || s.state == CommissionState.REJECTED) && s.payableMethods)
                    BubuButton(stringResource(if (s.state == CommissionState.REJECTED) R.string.gd_pay_again else R.string.gd_pay_commission), a.onPay, leadingIcon = "payment")
                if ((s.state == CommissionState.DUE || s.state == CommissionState.OVERDUE) && !s.payableMethods) BubuNoticeBanner(stringResource(R.string.gd_no_methods), BubuStatus.Warning, icon = "info")
                SectionHeader(stringResource(R.string.gd_this_week))
                GlassCard(Modifier.fillMaxWidth(), contentPadding = 16.dp) {
                    BubuInfoRow(stringResource(R.string.gd_jobs), s.weekJobs.toString())
                    BubuInfoRow(stringResource(R.string.gd_gross), money(s.weekGrossDzd))
                    BubuInfoRow(stringResource(R.string.gd_commission_rate), "${s.ratePercent}%")
                    BubuDivider()
                    BubuInfoRow(stringResource(R.string.gd_accrued), money(s.weekAccruedDzd), emphasize = true)
                }
                BubuNoticeBanner(stringResource(R.string.gd_weekly_explainer), BubuStatus.Info, icon = "weekly_settlement")
                BubuButton(stringResource(R.string.gd_settlement_history), a.onHistory, style = BubuButtonStyle.Glass, leadingIcon = "settlements", height = 48.dp)
            }
        }
    }
}

@Composable
private fun BubuInfoRowCard(label: String, value: String) { GlassCard(Modifier.fillMaxWidth(), contentPadding = 14.dp) { BubuInfoRow(label, value) } }

// ============================================================================ D55 — choose method + amount
data class PayMethodUi(val method: String, val enabled: Boolean, val account: String?, val holder: String?, val requiresProof: Boolean)
fun CommissionPaymentMethodInfo.toUi() = PayMethodUi(method, enabled, account, holder, requiresProof)

data class CommissionPayState(
    val methods: List<PayMethodUi> = emptyList(), val selected: String? = null, val payableDzd: Double = 0.0, val amountText: String = "",
    val reference: String = "", val proofName: String? = null, val busy: Boolean = false, val error: String? = null, val offline: Boolean = false,
    val loading: Boolean = false, val settlementWeek: String? = null,
)
data class CommissionPayActions(
    val onBack: () -> Unit = {}, val onSelect: (String) -> Unit = {}, val onAmount: (String) -> Unit = {}, val onNext: () -> Unit = {},
    val onReference: (String) -> Unit = {}, val onPickProof: () -> Unit = {}, val onTakeProof: () -> Unit = {}, val onSubmit: () -> Unit = {},
    val onCopy: (String) -> Unit = {}, val onRetry: () -> Unit = {},
)

private fun methodIcon(m: String) = when (m) { "flexy" -> "flexy"; "baridimob" -> "baridimob"; else -> "chargily" }
@Composable private fun methodName(m: String) = stringResource(when (m) { "flexy" -> R.string.gd_method_flexy; "baridimob" -> R.string.gd_method_baridimob; else -> R.string.gd_method_chargily })

private fun PayState_amount(s: CommissionPayState): Double? = s.amountText.toDoubleOrNull()

@Composable
fun DriverPayMethodContent(s: CommissionPayState, a: CommissionPayActions) {
    val amount = s.amountText.toDoubleOrNull()
    val amountOk = CommissionLogic.validateAmount(amount, s.payableDzd)
    BubuPage(
        stringResource(R.string.gd_pay_title), onBack = a.onBack, backDescription = stringResource(R.string.gd_back), subtitle = stringResource(R.string.gd_pay_step, 1, 3),
        footer = { BubuButton(stringResource(R.string.gd_continue), a.onNext, enabled = s.selected != null && amountOk && !s.offline, trailingIcon = "chevron_right") }
    ) {
        DriverOfflineStrip(s.offline)
        if (s.loading) { SkeletonCard(lines = 2); SkeletonCard(lines = 2); return@BubuPage }
        BubuBalanceCard(stringResource(R.string.gd_payable_now), money(s.payableDzd))
        SectionHeader(stringResource(R.string.gd_choose_method))
        if (s.methods.none { it.enabled }) BubuNoticeBanner(stringResource(R.string.gd_no_methods), BubuStatus.Warning, icon = "info")
        s.methods.forEach { m ->
            GlassOptionCard(s.selected == m.method, { if (m.enabled) a.onSelect(m.method) }, enabled = m.enabled) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    GlassIconTile(methodIcon(m.method), size = 44.dp)
                    androidx.compose.foundation.layout.Column(Modifier.weight(1f)) {
                        Text(methodName(m.method), style = BubuType.label.copy(fontSize = 16.sp))
                        Text(stringResource(if (!m.enabled) R.string.gd_method_unavailable else if (m.requiresProof) R.string.gd_method_needs_proof else R.string.gd_method_online), style = BubuType.bodySm)
                    }
                }
            }
        }
        BubuTextField(
            s.amountText, { a.onAmount(it.filter { c -> c.isDigit() || c == '.' }) }, label = stringResource(R.string.gd_amount_dzd), leadingIcon = "cash",
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            error = if (s.amountText.isNotBlank() && !amountOk) stringResource(R.string.gd_amount_invalid, money(s.payableDzd)) else null
        )
        if (s.error != null) BubuInlineError(s.error)
    }
}


// ============================================================================ D56 — instructions
@Composable
fun DriverPayInstructionsContent(s: CommissionPayState, a: CommissionPayActions) {
    val m = s.methods.firstOrNull { it.method == s.selected }
    BubuPage(
        stringResource(R.string.gd_instructions_title), onBack = a.onBack, backDescription = stringResource(R.string.gd_back), subtitle = stringResource(R.string.gd_pay_step, 2, 3),
        footer = { BubuButton(stringResource(R.string.gd_i_have_paid), a.onNext, trailingIcon = "chevron_right") }
    ) {
        if (m == null) { ErrorState(stringResource(R.string.gd_load_failed), retryText = stringResource(R.string.gd_retry), onRetry = a.onRetry); return@BubuPage }
        BubuBalanceCard(stringResource(R.string.gd_send_exactly), money(s.amountText.toDoubleOrNull() ?: 0.0))
        GlassCard(Modifier.fillMaxWidth(), contentPadding = 16.dp) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                GlassIconTile(methodIcon(m.method), size = 44.dp)
                Text(methodName(m.method), style = BubuType.heading)
            }
            Box(Modifier.height(10.dp))
            if (m.account != null) {
                BubuInfoRow(stringResource(if (m.method == "flexy") R.string.gd_flexy_number else R.string.gd_baridimob_rip), m.account)
                BubuButton(stringResource(R.string.gd_copy), { a.onCopy(m.account) }, style = BubuButtonStyle.Glass, leadingIcon = "share", height = 44.dp)
            } else BubuNoticeBanner(stringResource(R.string.gd_chargily_note), BubuStatus.Info, icon = "info")
            if (!m.holder.isNullOrBlank()) BubuInfoRow(stringResource(R.string.gd_account_holder), m.holder)
        }
        SectionHeader(stringResource(R.string.gd_how_to_pay))
        BubuTimeline(listOf(
            TimelineStep(stringResource(R.string.gd_step_send), stringResource(R.string.gd_step_send_sub), done = false, current = true),
            TimelineStep(stringResource(R.string.gd_step_proof), stringResource(if (m.requiresProof) R.string.gd_step_proof_sub else R.string.gd_step_proof_sub_ref)),
            TimelineStep(stringResource(R.string.gd_step_review), stringResource(R.string.gd_step_review_sub)),
        ))
    }
}

// ============================================================================ D57 — submit proof
@Composable
fun DriverPayProofContent(s: CommissionPayState, a: CommissionPayActions) {
    val m = s.methods.firstOrNull { it.method == s.selected }
    val canSubmit = CommissionLogic.canSubmit(
        m?.let { CommissionPaymentMethodInfo(it.method, it.enabled, requiresProof = it.requiresProof) }, s.proofName != null, s.reference,
        CommissionLogic.validateAmount(s.amountText.toDoubleOrNull(), s.payableDzd)
    ) && !s.offline
    BubuPage(
        stringResource(R.string.gd_proof_title), onBack = a.onBack, backDescription = stringResource(R.string.gd_back), subtitle = stringResource(R.string.gd_pay_step, 3, 3),
        footer = { BubuButton(stringResource(R.string.gd_submit_payment), a.onSubmit, loading = s.busy, enabled = canSubmit, leadingIcon = "proof_upload") }
    ) {
        DriverOfflineStrip(s.offline)
        GlassCard(Modifier.fillMaxWidth(), contentPadding = 16.dp) {
            BubuInfoRow(stringResource(R.string.gd_method), if (m != null) methodName(m.method) else "")
            BubuInfoRow(stringResource(R.string.gd_amount_dzd), money(s.amountText.toDoubleOrNull() ?: 0.0), emphasize = true)
        }
        SectionHeader(stringResource(if (m?.requiresProof == false) R.string.gd_proof_optional else R.string.gd_proof_required))
        GlassCard(Modifier.fillMaxWidth(), contentPadding = 16.dp) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                GlassIconTile(if (s.proofName != null) "success_circle" else "proof_upload", size = 56.dp, tint = if (s.proofName != null) BubuColor.SuccessSoft else null)
                androidx.compose.foundation.layout.Column(Modifier.weight(1f)) {
                    Text(s.proofName ?: stringResource(R.string.gd_no_proof), style = BubuType.label)
                    Text(stringResource(R.string.gd_proof_hint), style = BubuType.caption)
                }
            }
            Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                BubuButton(stringResource(R.string.gd_gallery), a.onPickProof, Modifier.weight(1f), style = BubuButtonStyle.Glass, leadingIcon = "upload", height = 48.dp)
                BubuButton(stringResource(R.string.gd_camera), a.onTakeProof, Modifier.weight(1f), style = BubuButtonStyle.Glass, leadingIcon = "camera", height = 48.dp)
            }
        }
        BubuTextField(s.reference, a.onReference, label = stringResource(if (m?.method == "chargily") R.string.gd_reference_required else R.string.gd_reference_optional), leadingIcon = "receipt")
        if (s.error != null) BubuInlineError(s.error)
    }
}

// ============================================================================ D58 — payment submitted / pending review ; D59 — confirmed
data class PaymentResultState(val amountDzd: Double, val method: String? = null, val reference: String? = null, val date: String? = null)
data class PaymentResultActions(val onPrimary: () -> Unit = {}, val onSecondary: () -> Unit = {})

@Composable
fun DriverPaymentPendingContent(s: PaymentResultState, a: PaymentResultActions) {
    BubuPage(stringResource(R.string.gd_payment_status)) {
        Box(Modifier.height(24.dp))
        BubuStatusHero("pending_review", stringResource(R.string.gd_submitted_title), body = stringResource(R.string.gd_submitted_body), tone = BubuTone.Warning)
        GlassCard(Modifier.fillMaxWidth(), contentPadding = 16.dp) {
            BubuInfoRow(stringResource(R.string.gd_amount_dzd), money(s.amountDzd), emphasize = true)
            if (s.method != null) BubuInfoRow(stringResource(R.string.gd_method), methodName(s.method))
            if (!s.reference.isNullOrBlank()) BubuInfoRow(stringResource(R.string.gd_reference), s.reference)
            if (!s.date.isNullOrBlank()) BubuInfoRow(stringResource(R.string.gd_date), s.date)
            BubuInfoRow(stringResource(R.string.gd_status), stringResource(R.string.gd_status_pending))
        }
        BubuButton(stringResource(R.string.gd_back_to_commission), a.onPrimary)
        BubuButton(stringResource(R.string.gd_home), a.onSecondary, style = BubuButtonStyle.Glass)
    }
}

@Composable
fun DriverPaymentConfirmedContent(s: PaymentResultState, a: PaymentResultActions) {
    BubuPage(stringResource(R.string.gd_payment_status)) {
        Box(Modifier.height(24.dp))
        BubuStatusHero("payment_confirmed", stringResource(R.string.gd_confirmed_title), body = stringResource(R.string.gd_confirmed_body), tone = BubuTone.Success)
        GlassCard(Modifier.fillMaxWidth(), contentPadding = 16.dp) {
            BubuInfoRow(stringResource(R.string.gd_amount_dzd), money(s.amountDzd), emphasize = true, valueColor = BubuColor.Success)
            if (s.method != null) BubuInfoRow(stringResource(R.string.gd_method), methodName(s.method))
            if (!s.date.isNullOrBlank()) BubuInfoRow(stringResource(R.string.gd_date), s.date)
            BubuInfoRow(stringResource(R.string.gd_status), stringResource(R.string.gd_status_verified))
        }
        BubuButton(stringResource(R.string.gd_home), a.onPrimary)
        BubuButton(stringResource(R.string.gd_settlement_history), a.onSecondary, style = BubuButtonStyle.Glass)
    }
}

// ============================================================================ D61 — settlement history (+ detail)
data class SettlementRowUi(val id: String, val week: String, val dueDzd: Double, val paidDzd: Double, val outstandingDzd: Double, val status: String, val dueDate: String?)
data class SettlementHistoryState(val loading: Boolean = false, val error: Boolean = false, val rows: List<SettlementRowUi> = emptyList(), val offline: Boolean = false)
data class SettlementHistoryActions(val onBack: () -> Unit = {}, val onOpen: (String) -> Unit = {}, val onRetry: () -> Unit = {})

@Composable
fun settlementStatusLabel(status: String) = stringResource(when (status) {
    "paid" -> R.string.gd_st_paid; "partially_paid" -> R.string.gd_st_partial; "overdue" -> R.string.gd_st_overdue; "waived" -> R.string.gd_st_waived; else -> R.string.gd_st_due
})
fun settlementTone(status: String) = when (status) { "paid" -> BubuStatus.Success; "overdue" -> BubuStatus.Danger; "waived" -> BubuStatus.Neutral; "partially_paid" -> BubuStatus.Warning; else -> BubuStatus.Info }

@Composable
fun DriverSettlementHistoryContent(s: SettlementHistoryState, a: SettlementHistoryActions) {
    BubuPage(stringResource(R.string.gd_settlement_history), onBack = a.onBack, backDescription = stringResource(R.string.gd_back), subtitle = stringResource(R.string.gd_settlement_sub)) {
        DriverOfflineStrip(s.offline)
        when {
            s.loading -> { SkeletonCard(lines = 2); SkeletonCard(lines = 2); SkeletonCard(lines = 2) }
            s.error -> ErrorState(stringResource(R.string.gd_load_failed), retryText = stringResource(R.string.gd_retry), onRetry = a.onRetry)
            s.rows.isEmpty() -> EmptyState(stringResource(R.string.gd_settlements_empty), body = stringResource(R.string.gd_settlements_empty_body))
            else -> s.rows.forEach { r ->
                GlassListRow(
                    r.week, subtitle = stringResource(R.string.gd_due_paid, money(r.dueDzd), money(r.paidDzd)), icon = "weekly_settlement", onClick = { a.onOpen(r.id) },
                    trailing = { StatusBadge(settlementStatusLabel(r.status), settlementTone(r.status)) }, showChevron = true
                )
            }
        }
    }
}

data class SettlementDetailState(
    val loading: Boolean = false, val error: Boolean = false, val row: SettlementRowUi? = null,
    val accruals: List<Triple<String, String, Double>> = emptyList(), // (kind label key, date, commission)
    val payments: List<PaymentRowUi> = emptyList(), val canPay: Boolean = false,
)
data class PaymentRowUi(val method: String, val amountDzd: Double, val status: String, val date: String, val reason: String?)
data class SettlementDetailActions(val onBack: () -> Unit = {}, val onPay: () -> Unit = {}, val onRetry: () -> Unit = {})

@Composable
fun DriverSettlementDetailContent(s: SettlementDetailState, a: SettlementDetailActions) {
    BubuPage(
        stringResource(R.string.gd_settlement_detail), onBack = a.onBack, backDescription = stringResource(R.string.gd_back),
        footer = if (s.canPay) { { BubuButton(stringResource(R.string.gd_pay_commission), a.onPay, leadingIcon = "payment") } } else null
    ) {
        if (s.loading) { SkeletonCard(lines = 3); return@BubuPage }
        if (s.error || s.row == null) { ErrorState(stringResource(R.string.gd_load_failed), retryText = stringResource(R.string.gd_retry), onRetry = a.onRetry); return@BubuPage }
        GlassCard(Modifier.fillMaxWidth(), contentPadding = 16.dp) {
            Row(verticalAlignment = Alignment.CenterVertically) { Text(s.row.week, style = BubuType.heading, modifier = Modifier.weight(1f)); StatusBadge(settlementStatusLabel(s.row.status), settlementTone(s.row.status)) }
            BubuInfoRow(stringResource(R.string.gd_commission_due), money(s.row.dueDzd))
            BubuInfoRow(stringResource(R.string.gd_paid), money(s.row.paidDzd), valueColor = BubuColor.Success)
            BubuInfoRow(stringResource(R.string.gd_outstanding), money(s.row.outstandingDzd), emphasize = true)
            if (s.row.dueDate != null) BubuInfoRow(stringResource(R.string.gd_due_by), isoDate(s.row.dueDate))
        }
        if (s.payments.isNotEmpty()) {
            SectionHeader(stringResource(R.string.gd_payments))
            s.payments.forEach { p ->
                GlassListRow(
                    methodName(p.method), subtitle = listOfNotNull(p.date, p.reason).joinToString(" · "), icon = methodIcon(p.method),
                    trailing = { Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) { AmountPill(money(p.amountDzd), positive = p.status == "approved"); } }
                )
                StatusBadge(stringResource(when (p.status) { "approved" -> R.string.gd_status_verified; "rejected" -> R.string.gd_status_rejected; else -> R.string.gd_status_pending }), when (p.status) { "approved" -> BubuStatus.Success; "rejected" -> BubuStatus.Danger; else -> BubuStatus.Warning })
            }
        }
        if (s.accruals.isNotEmpty()) {
            SectionHeader(stringResource(R.string.gd_jobs))
            s.accruals.forEach { (kind, date, c) -> GlassListRow(kind, subtitle = date, icon = "commission", trailing = { AmountPill(money(c), positive = false) }) }
        }
    }
}
