package dz.kherja.app.ui.screens.driver.glass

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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dz.kherja.app.R
import dz.kherja.app.data.model.CommissionState
import dz.kherja.app.ui.glass.*

// ============================================================================ D54 — commission dashboard (Stitch d54_commission_dashboard)
data class PaymentRowUi(val id: String, val method: String, val amountDzd: Double, val status: String, val date: String, val reference: String?, val reason: String?)

data class CommissionUi(
    val state: CommissionState = CommissionState.NONE,
    val ratePercent: Int? = null,
    val outstandingDzd: Double = 0.0,
    val totalDueDzd: Double = 0.0,
    val totalPaidDzd: Double = 0.0,
    val pendingReviewDzd: Double = 0.0,
    val overdueDzd: Double = 0.0,
    val dueText: String? = null,
    val rejectionReason: String? = null,
    val recent: List<PaymentRowUi> = emptyList(),
    val loading: Boolean = false,
    val error: String? = null,
    val offline: Boolean = false,
)

data class CommissionActions(
    val onBack: () -> Unit = {}, val onPay: () -> Unit = {}, val onHistory: () -> Unit = {}, val onRetry: () -> Unit = {}, val onOverdue: () -> Unit = {},
)

@Composable
fun CommissionDashboardContent(s: CommissionUi, a: CommissionActions) {
    val canPay = s.outstandingDzd > 0.005 && s.state != CommissionState.PENDING_REVIEW
    DriverFormPage(
        title = stringResource(R.string.gd_commission_balance), onBack = a.onBack, backDescription = stringResource(R.string.gd_back),
        trailing = { s.ratePercent?.let { DriverChip(stringResource(R.string.gd_rate_pct, it)) } },
        notice = { DriverOfflineStrip(s.offline) },
        footer = {
            if (canPay) DriverButton(
                stringResource(R.string.gd_pay_commission_amount, money(s.outstandingDzd)), a.onPay, leadingIcon = "payments",
                style = if (s.state == CommissionState.OVERDUE) BubuButtonStyle.Burgundy else BubuButtonStyle.Primary
            )
        }
    ) {
        if (s.loading && s.recent.isEmpty() && s.totalDueDzd == 0.0) { SkeletonCard(lines = 3); SkeletonCard(); return@DriverFormPage }
        if (s.error != null && s.totalDueDzd == 0.0 && s.recent.isEmpty()) { ErrorState(s.error, retryText = stringResource(R.string.gd_retry), onRetry = a.onRetry); return@DriverFormPage }
        BalanceCard(s)
        StateBanner(s, a)
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.gd_recent_settlements), style = BubuType.heading.copy(fontSize = androidx.compose.ui.unit.TextUnit(20f, androidx.compose.ui.unit.TextUnitType.Sp)), modifier = Modifier.weight(1f))
            if (s.recent.isNotEmpty()) DriverTextButton(stringResource(R.string.gd_see_all), a.onHistory)
        }
        if (s.recent.isEmpty()) Text(stringResource(R.string.gd_no_settlements), style = BubuType.body.copy(color = BubuColor.TextSecondary))
        s.recent.take(3).forEach { PaymentCard(it) }
    }
}

@Composable
private fun BalanceCard(s: CommissionUi) {
    val shape = RoundedCornerShape(BubuRadius.Card)
    Column(Modifier.fillMaxWidth().bubuShadow(y = 16.dp, blur = 36.dp, shape = shape, color = BubuColor.Blue, alpha = 0.25f).clip(shape).background(DriverHeroBrush).padding(24.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.gd_outstanding_commission), style = BubuType.body.copy(color = Color.White.copy(alpha = 0.9f)), modifier = Modifier.weight(1f))
            if (s.dueText != null && s.outstandingDzd > 0.005) DriverChip(stringResource(R.string.gd_due_on, s.dueText), bg = BubuColor.WarningSoft, fg = BubuColor.OnWarningSoft)
        }
        Text(money(s.outstandingDzd), style = BubuType.title.copy(color = Color.White, fontSize = androidx.compose.ui.unit.TextUnit(34f, androidx.compose.ui.unit.TextUnitType.Sp)), modifier = Modifier.padding(top = 8.dp), maxLines = 1)
        Box(Modifier.padding(vertical = 16.dp).fillMaxWidth().height(1.dp).background(Color.White.copy(alpha = 0.25f)))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            HeroStat(stringResource(R.string.gd_total_due), money(s.totalDueDzd), Modifier.weight(1f))
            HeroStat(stringResource(R.string.gd_paid_total), money(s.totalPaidDzd), Modifier.weight(1f))
        }
    }
}

@Composable
private fun StateBanner(s: CommissionUi, a: CommissionActions) {
    when (s.state) {
        CommissionState.NONE -> BubuNoticeBanner(stringResource(R.string.gd_cm_none), BubuStatus.Info, icon = "check_circle")
        CommissionState.SETTLED -> BubuNoticeBanner(stringResource(R.string.gd_cm_settled), BubuStatus.Success, icon = "check_circle")
        CommissionState.DUE -> BubuNoticeBanner(stringResource(R.string.gd_cm_due, s.dueText ?: stringResource(R.string.gd_dash)), BubuStatus.Warning, icon = "info")
        CommissionState.PENDING_REVIEW -> BubuNoticeBanner(stringResource(R.string.gd_cm_pending, money(s.pendingReviewDzd)), BubuStatus.Info, icon = "hourglass_top")
        CommissionState.REJECTED -> BubuNoticeBanner(
            if (s.rejectionReason.isNullOrBlank()) stringResource(R.string.gd_cm_rejected_plain) else stringResource(R.string.gd_cm_rejected, s.rejectionReason), BubuStatus.Danger, icon = "error",
        )
        CommissionState.OVERDUE -> BubuNoticeBanner(stringResource(R.string.gd_cm_overdue, money(s.overdueDzd)), BubuStatus.Danger, icon = "warning", actionText = stringResource(R.string.gd_details), onAction = a.onOverdue)
    }
}

@Composable
fun PaymentCard(p: PaymentRowUi, modifier: Modifier = Modifier, onClick: (() -> Unit)? = null) {
    GlassCard(modifier.fillMaxWidth(), contentPadding = 16.dp, onClick = onClick) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f)) {
                Text(paymentTitle(p.method), style = BubuType.section.copy(fontSize = androidx.compose.ui.unit.TextUnit(17f, androidx.compose.ui.unit.TextUnitType.Sp)), maxLines = 1)
                Text(listOfNotNull(p.date, p.reference?.takeIf { it.isNotBlank() }?.let { "Ref #$it" }).joinToString(" • "), style = BubuType.bodySm.copy(color = BubuColor.TextSecondary), maxLines = 1)
                if (p.status == "rejected" && !p.reason.isNullOrBlank()) Text(p.reason, style = BubuType.bodySm.copy(color = BubuColor.Danger), maxLines = 2)
            }
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(money(p.amountDzd), style = BubuType.priceSm.copy(color = when (p.status) { "approved" -> BubuColor.Success; "rejected" -> BubuColor.TextSecondary; else -> BubuColor.Navy }), maxLines = 1)
                StatusBadge(
                    stringResource(when (p.status) { "approved" -> R.string.gd_pay_verified; "rejected" -> R.string.gd_pay_rejected; else -> R.string.gd_pay_pending }),
                    when (p.status) { "approved" -> BubuStatus.Success; "rejected" -> BubuStatus.Danger; else -> BubuStatus.Warning }
                )
            }
        }
    }
}

@Composable
fun paymentTitle(method: String): String = stringResource(when (method) { "baridimob" -> R.string.gd_pm_baridimob_t; "chargily" -> R.string.gd_pm_chargily_t; else -> R.string.gd_pm_flexy_t })

// ============================================================================ D60 — unpaid commission (account restricted)
data class OverdueUi(val overdueDzd: Double = 0.0, val deadlineText: String? = null, val offline: Boolean = false)

@Composable
fun CommissionOverdueContent(s: OverdueUi, onSettle: () -> Unit, onHistory: () -> Unit, onBack: () -> Unit) {
    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(BubuColor.LightBurgundy, BubuColor.Background)))) {
        Column(Modifier.fillMaxSize()) {
            DriverTopBar("", onBack, backDescription = stringResource(R.string.gd_back))
            // Scrolls (large font / small phones); the pay button below is pinned so "how do I fix this" is always one tap away.
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Box(Modifier.size(64.dp).clip(CircleShape).background(BubuColor.DangerSoft), contentAlignment = Alignment.Center) { BubuIcon("warning", size = 32.dp, tint = BubuColor.OnDangerSoft) }
                Text(stringResource(R.string.gd_overdue_title), style = BubuType.heading, textAlign = TextAlign.Center)
                WhiteCard {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(R.string.gd_outstanding_balance), style = BubuType.body.copy(color = BubuColor.TextSecondary), modifier = Modifier.weight(1f))
                        StatusBadge(stringResource(R.string.gd_account_restricted), BubuStatus.Danger)
                    }
                    Text(money(s.overdueDzd), style = BubuType.display.copy(color = BubuColor.Burgundy), modifier = Modifier.padding(vertical = 8.dp), maxLines = 1)
                    if (s.deadlineText != null) Text(stringResource(R.string.gd_overdue_hint, s.deadlineText), style = BubuType.body.copy(color = BubuColor.TextSecondary))
                }
                WhiteCard {
                    Text(stringResource(R.string.dv_overdue_why_title), style = BubuType.label)
                    Text(stringResource(R.string.dv_overdue_why_body), style = BubuType.bodyLg.copy(color = BubuColor.TextSecondary), modifier = Modifier.padding(top = 6.dp))
                }
                WhiteCard {
                    Text(stringResource(R.string.dv_overdue_steps_title), style = BubuType.label)
                    Column(Modifier.padding(top = 10.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        listOf(R.string.dv_overdue_step1, R.string.dv_overdue_step2, R.string.dv_overdue_step3).forEachIndexed { i, res ->
                            Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                Box(Modifier.size(28.dp).clip(CircleShape).background(BubuColor.Blue), contentAlignment = Alignment.Center) { Text("${i + 1}", style = BubuType.labelMd.copy(color = Color.White)) }
                                Text(stringResource(res), style = BubuType.bodyLg, modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
            Column(Modifier.padding(horizontal = 16.dp).padding(top = 8.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                DriverOfflineStrip(s.offline)
                DriverButton(stringResource(R.string.gd_settle_now), onSettle, style = BubuButtonStyle.Burgundy)
                DriverButton(stringResource(R.string.gd_view_history), onHistory, style = BubuButtonStyle.Glass, compact = true)
            }
        }
    }
}

// ============================================================================ D55 — pay commission: choose method
data class MethodOption(val key: String, val enabled: Boolean)

data class PayMethodUi(val amountDzd: Double = 0.0, val methods: List<MethodOption> = emptyList(), val selected: String? = null, val loading: Boolean = false, val error: String? = null, val noTarget: Boolean = false)

@Composable
fun CommissionMethodContent(s: PayMethodUi, onSelect: (String) -> Unit, onNext: () -> Unit, onBack: () -> Unit, onRetry: () -> Unit = {}) {
    DriverFormPage(
        title = stringResource(R.string.gd_pay_commission), onBack = onBack, backDescription = stringResource(R.string.gd_back),
        footer = { DriverButton(stringResource(R.string.gd_view_instructions), onNext, trailingIcon = "arrow_forward", enabled = s.selected != null && !s.noTarget) }
    ) {
        WhiteCard(padding = 20.dp) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.gd_amount_to_settle), style = BubuType.label.copy(color = BubuColor.TextSecondary), modifier = Modifier.weight(1f))
                Text(money(s.amountDzd), style = BubuType.heading.copy(color = BubuColor.Blue), maxLines = 1)
            }
        }
        if (s.noTarget) BubuNoticeBanner(stringResource(R.string.gd_pay_no_settlement), BubuStatus.Info, icon = "info")
        Text(stringResource(R.string.gd_select_method), style = BubuType.label)
        when {
            s.loading -> { SkeletonCard(); SkeletonCard() }
            s.error != null -> ErrorState(s.error, retryText = stringResource(R.string.gd_retry), onRetry = onRetry)
            s.methods.isEmpty() -> Text(stringResource(R.string.gd_no_methods), style = BubuType.body.copy(color = BubuColor.TextSecondary))
            else -> s.methods.forEach { m ->
                val sel = s.selected == m.key
                val shape = RoundedCornerShape(BubuRadius.Card)
                Row(
                    Modifier.fillMaxWidth().clip(shape).background(if (sel) BubuColor.SurfaceLow else Color.White.copy(alpha = 0.9f))
                        .border(if (sel) 2.dp else 1.dp, if (sel) BubuColor.Blue else BubuColor.OutlineVariant.copy(alpha = 0.5f), shape)
                        .pressScale({ if (m.enabled) onSelect(m.key) }).padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    val (icon, bg, fg) = when (m.key) {
                        "baridimob" -> Triple("account_balance", if (sel) BubuColor.Blue else BubuColor.LightBlue, if (sel) Color.White else BubuColor.Blue)
                        "chargily" -> Triple("credit_card", BubuColor.LightBlue, BubuColor.Navy)
                        else -> Triple("storefront", BubuColor.LightBurgundy, BubuColor.Burgundy)
                    }
                    Box(Modifier.size(44.dp).clip(RoundedCornerShape(BubuRadius.Md)).background(bg), contentAlignment = Alignment.Center) { BubuIcon(icon, size = 24.dp, tint = fg) }
                    Column(Modifier.weight(1f)) {
                        Text(paymentTitle(m.key), style = BubuType.section.copy(fontSize = androidx.compose.ui.unit.TextUnit(17f, androidx.compose.ui.unit.TextUnitType.Sp)))
                        Text(stringResource(when (m.key) { "baridimob" -> R.string.gd_pm_baridimob_s; "chargily" -> R.string.gd_pm_chargily_s; else -> R.string.gd_pm_flexy_s }), style = BubuType.body.copy(color = BubuColor.TextSecondary))
                        if (!m.enabled) Text(stringResource(R.string.gd_method_unavailable), style = BubuType.bodySm.copy(color = BubuColor.Danger))
                    }
                    if (sel) BubuIcon("check_circle", size = 24.dp, tint = BubuColor.Blue, filled = true) else BubuRadio(false)
                }
            }
        }
    }
}

// ============================================================================ D56 / D57 — payment instructions + proof
data class PayInstructionsUi(
    val method: String = "baridimob", val account: String? = null, val holder: String? = null,
    val amountText: String = "", val payableDzd: Double = 0.0, val amountInvalid: Boolean = false,
    val reference: String = "", val proofAttached: Boolean = false, val needsProof: Boolean = true,
    val submitting: Boolean = false, val errorText: String? = null, val offline: Boolean = false,
)

data class PayInstructionsActions(
    val onAmount: (String) -> Unit = {}, val onReference: (String) -> Unit = {}, val onPickProof: () -> Unit = {}, val onClearProof: () -> Unit = {},
    val onSubmit: () -> Unit = {}, val onBack: () -> Unit = {},
)

@Composable
fun CommissionInstructionsContent(s: PayInstructionsUi, a: PayInstructionsActions) {
    val canSubmit = !s.offline && !s.amountInvalid && s.amountText.isNotBlank() && (!s.needsProof || s.proofAttached || (s.method == "chargily" && s.reference.isNotBlank()))
    DriverFormPage(
        title = stringResource(R.string.gd_payment_instructions), onBack = a.onBack, backDescription = stringResource(R.string.gd_back), notice = { DriverOfflineStrip(s.offline) },
        footer = { DriverButton(stringResource(R.string.gd_submit_payment), a.onSubmit, loading = s.submitting, enabled = canSubmit) }
    ) {
        WhiteCard {
            Text(paymentTitle(s.method), style = BubuType.heading)
            Spacer(Modifier.height(8.dp))
            Text(stringResource(when (s.method) { "baridimob" -> R.string.gd_instr_baridimob; "chargily" -> R.string.gd_instr_chargily; else -> R.string.gd_instr_flexy }), style = BubuType.body.copy(color = BubuColor.TextSecondary))
            if (s.account != null) {
                Spacer(Modifier.height(12.dp))
                Text(stringResource(if (s.method == "baridimob") R.string.gd_rip_label else R.string.gd_account_label), style = BubuType.bodySm)
                Text(s.account, style = BubuType.mono.copy(fontSize = androidx.compose.ui.unit.TextUnit(18f, androidx.compose.ui.unit.TextUnitType.Sp)))
            }
            if (!s.holder.isNullOrBlank()) { Text(stringResource(R.string.gd_holder_label), style = BubuType.bodySm, modifier = Modifier.padding(top = 8.dp)); Text(s.holder, style = BubuType.label) }
        }
        WhiteCard {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                BubuTextField(
                    s.amountText, a.onAmount, label = stringResource(R.string.gd_amount_dzd), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    error = if (s.amountInvalid) stringResource(R.string.gd_amount_max, money(s.payableDzd)) else null
                )
                BubuTextField(s.reference, a.onReference, label = stringResource(R.string.gd_reference), placeholder = stringResource(R.string.gd_reference_hint))
                Text(stringResource(R.string.gd_proof_label), style = BubuType.label)
                if (s.proofAttached) BubuNoticeBanner(stringResource(R.string.gd_proof_attached), BubuStatus.Success, icon = "check_circle", actionText = stringResource(R.string.gd_remove), onAction = a.onClearProof)
                else DriverButton(stringResource(R.string.gd_attach_proof), a.onPickProof, style = BubuButtonStyle.Glass, leadingIcon = "upload_file", compact = true)
                if (s.needsProof && !s.proofAttached) Text(stringResource(R.string.gd_proof_required), style = BubuType.bodySm)
                if (s.errorText != null) BubuInlineError(s.errorText)
            }
        }
    }
}

// ============================================================================ D58 / D59 — payment pending / confirmed
@Composable
fun CommissionResultContent(confirmed: Boolean, amountDzd: Double, method: String, rejected: Boolean = false, reason: String? = null, onDone: () -> Unit, onHistory: () -> Unit) {
    DriverFormPage(
        title = "", onBack = null,
        footer = {
            DriverButton(stringResource(R.string.gd_done), onDone)
            DriverButton(stringResource(R.string.gd_view_history), onHistory, style = BubuButtonStyle.Glass, compact = true)
        }
    ) {
        Spacer(Modifier.height(48.dp))
        DriverStatusHero(
            if (rejected) "error" else if (confirmed) "check_circle" else "hourglass_top",
            stringResource(if (rejected) R.string.gd_pay_rejected_title else if (confirmed) R.string.gd_pay_confirmed_title else R.string.gd_pay_pending_title),
            body = if (rejected && !reason.isNullOrBlank()) reason else stringResource(if (rejected) R.string.gd_pay_rejected_body else if (confirmed) R.string.gd_pay_confirmed_body else R.string.gd_pay_pending_body),
            tone = if (rejected) BubuTone.Danger else if (confirmed) BubuTone.Success else BubuTone.Warning
        )
        WhiteCard {
            LabeledAmountRow(stringResource(R.string.gd_amount_dzd), money(amountDzd))
            Spacer(Modifier.height(8.dp))
            LabeledAmountRow(stringResource(R.string.gd_method), paymentTitle(method))
        }
    }
}

// ============================================================================ D61 — settlement history
data class SettlementRowUi(val id: String, val range: String, val dueDzd: Double, val outstandingDzd: Double, val status: String)

data class SettlementHistoryUi(
    val payments: List<PaymentRowUi> = emptyList(), val settlements: List<SettlementRowUi> = emptyList(), val tab: Int = 0,
    val loading: Boolean = false, val error: String? = null, val offline: Boolean = false,
)

@Composable
fun SettlementHistoryContent(s: SettlementHistoryUi, onTab: (Int) -> Unit, onBack: () -> Unit, onRetry: () -> Unit, onPayment: (PaymentRowUi) -> Unit = {}) {
    DriverFormPage(title = stringResource(R.string.gd_settlement_history), onBack = onBack, backDescription = stringResource(R.string.gd_back), notice = { DriverOfflineStrip(s.offline) }) {
        BubuSegmentedTabs(listOf(stringResource(R.string.gd_payments), stringResource(R.string.gd_weeks)), s.tab, onTab)
        when {
            s.loading && s.payments.isEmpty() && s.settlements.isEmpty() -> { SkeletonCard(); SkeletonCard(); SkeletonCard() }
            s.error != null && s.payments.isEmpty() && s.settlements.isEmpty() -> ErrorState(s.error, retryText = stringResource(R.string.gd_retry), onRetry = onRetry)
            s.tab == 0 -> if (s.payments.isEmpty()) EmptyState(stringResource(R.string.gd_no_settlements)) else s.payments.forEach { p -> PaymentCard(p, onClick = { onPayment(p) }) }
            else -> if (s.settlements.isEmpty()) EmptyState(stringResource(R.string.gd_no_weeks)) else s.settlements.forEach { w ->
                GlassListRow(
                    w.range, subtitle = stringResource(R.string.gd_due_outstanding, money(w.dueDzd), money(w.outstandingDzd)), icon = "receipt_long",
                    trailing = {
                        StatusBadge(
                            stringResource(when (w.status) { "paid" -> R.string.gd_wk_paid; "overdue" -> R.string.gd_wk_overdue; "partially_paid" -> R.string.gd_wk_partial; "waived" -> R.string.gd_wk_waived; else -> R.string.gd_wk_due }),
                            when (w.status) { "paid", "waived" -> BubuStatus.Success; "overdue" -> BubuStatus.Danger; else -> BubuStatus.Warning }
                        )
                    }
                )
            }
        }
    }
}
