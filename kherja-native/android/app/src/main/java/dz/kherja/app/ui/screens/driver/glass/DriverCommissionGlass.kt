package dz.kherja.app.ui.screens.driver.glass

import dz.kherja.app.ui.glass.BubuColor
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import dz.kherja.app.R
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import dz.kherja.app.ui.glass.motion.BubuEnterItem
import dz.kherja.app.data.repository.ProofResult
import dz.kherja.app.data.model.*
import dz.kherja.app.ui.glass.*

// ============================================================================ D54 — commission dashboard (Stitch d54_commission_dashboard)
data class PaymentRowUi(val id: String, val method: String, val amountDzd: Double, val status: String, val date: String, val reference: String?, val reason: String?, val settlementId: String? = null)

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
    /** What can still be sent now (outstanding minus amounts reserved by payments under review). */
    val payableDzd: Double = outstandingDzd,
    /** Payments waiting for the driver's answer (status needs_info) = ACTION REQUIRED. */
    val needsInfoCount: Int = 0,
    val needsInfoPaymentId: String? = null,
)

data class CommissionActions(
    val onBack: () -> Unit = {}, val onPay: () -> Unit = {}, val onHistory: () -> Unit = {}, val onRetry: () -> Unit = {}, val onOverdue: () -> Unit = {},
    val onPayment: (PaymentRowUi) -> Unit = {}, val onAnswer: () -> Unit = {},
)

@Composable
fun CommissionDashboardContent(s: CommissionUi, a: CommissionActions) {
    val canPay = s.payableDzd > 0.005
    val blank = (s.loading && s.recent.isEmpty() && s.totalDueDzd == 0.0) || (s.error != null && s.totalDueDzd == 0.0 && s.recent.isEmpty())
    NBDriverPage(
        title = stringResource(R.string.gd_commission_balance), onBack = a.onBack, backDescription = stringResource(R.string.gd_back),
        trailing = { s.ratePercent?.let { DriverChip(stringResource(R.string.gd_rate_pct, it)) } },
        notice = { DriverOfflineStrip(s.offline) },
        header = if (blank) null else ({ BalanceHeader(s) }),
        footer = {
            if (canPay) NBButton(
                stringResource(R.string.gd_pay_commission_amount, money(s.payableDzd)), a.onPay, leadingIcon = "payments",
                style = if (s.state == CommissionState.OVERDUE) BubuButtonStyle.Accent else BubuButtonStyle.Primary
            )
        }
    ) {
        if (s.loading && s.recent.isEmpty() && s.totalDueDzd == 0.0) { SkeletonCard(lines = 3); SkeletonCard(); return@NBDriverPage }
        if (s.error != null && s.totalDueDzd == 0.0 && s.recent.isEmpty()) { ErrorState(s.error, retryText = stringResource(R.string.gd_retry), onRetry = a.onRetry); return@NBDriverPage }
        if (s.needsInfoCount > 0) BubuEnterItem(0) { BubuNoticeBanner(stringResource(R.string.cp_dash_needs_info), BubuStatus.Danger, icon = "error", actionText = stringResource(R.string.cp_answer), onAction = a.onAnswer) }
        BubuEnterItem(1) { StateBanner(s, a) }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.gd_recent_settlements), style = BubuType.heading.copy(fontSize = 20.sp), modifier = Modifier.weight(1f))
            if (s.recent.isNotEmpty()) DriverTextButton(stringResource(R.string.gd_see_all), a.onHistory)
        }
        if (s.recent.isEmpty()) Text(stringResource(R.string.gd_no_settlements), style = BubuType.body.copy(color = BubuColor.TextSecondary))
        s.recent.take(3).forEachIndexed { i, p -> BubuEnterItem(2 + i) { PaymentCard(p, onClick = { a.onPayment(p) }) } }
    }
}

/** Outstanding commission inside the dark header: big amount (counts up), due-date chip and the total due / paid panels. */
@Composable
private fun BalanceHeader(s: CommissionUi) {
    // board "Commission": violet glass card — due-date line, the outstanding amount, the rate; then total due / paid
    dz.kherja.app.ui.glass.VioletGlassCard(Modifier.fillMaxWidth()) {
        Text(
            if (s.dueText != null && s.outstandingDzd > 0.005) stringResource(R.string.gd_due_on, s.dueText) else stringResource(R.string.gd_outstanding_commission),
            style = BubuType.label.copy(color = Color(0xFFE4DCFF), fontSize = 13.sp), maxLines = 2
        )
        NBAmount(s.outstandingDzd, size = 32.sp, color = Color.White)
        s.ratePercent?.let { Text(stringResource(R.string.gd_rate_pct, it), style = BubuType.bodySm.copy(color = Color(0xFFE4DCFF), fontSize = 12.sp)) }
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        StatPanel(stringResource(R.string.gd_total_due), money(s.totalDueDzd), Modifier.weight(1f))
        StatPanel(stringResource(R.string.gd_paid_total), money(s.totalPaidDzd), Modifier.weight(1f))
    }
}

@Composable
private fun StatPanel(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier.bubuShadow(y = 8.dp, blur = 22.dp, shape = RoundedCornerShape(22.dp), color = BubuColor.ShadowNavy, alpha = 0.08f).clip(RoundedCornerShape(22.dp)).background(Color.White).padding(horizontal = 14.dp, vertical = 12.dp)) {
        Text(label, style = BubuType.bodySm.copy(color = NBPalette.Muted), maxLines = 2)
        Text(value, style = BubuType.bodyLg.copy(color = BubuColor.Navy, fontWeight = FontWeight.ExtraBold), maxLines = 1)
    }
}

@Composable
private fun StateBanner(s: CommissionUi, a: CommissionActions) {
    when (s.state) {
        CommissionState.NONE -> BubuNoticeBanner(stringResource(R.string.gd_cm_none), BubuStatus.Info, icon = "check_circle")
        CommissionState.SETTLED -> BubuNoticeBanner(stringResource(R.string.gd_cm_settled), BubuStatus.Success, icon = "check_circle")
        CommissionState.NEEDS_INFO -> Unit // the action-required banner above is the message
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
    val st = PayStatus.of(p.status)
    GlassCard(modifier.fillMaxWidth(), contentPadding = 16.dp, onClick = onClick) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            NBIconTile(if (p.method == "baridimob") "account_balance" else "storefront", size = 44.dp)
            Column(Modifier.weight(1f)) {
                Text(paymentTitle(p.method), style = BubuType.section.copy(fontSize = 17.sp), maxLines = 1)
                Text(listOfNotNull(p.date, p.reference?.takeIf { it.isNotBlank() }?.let { "#$it" }).joinToString(" • "), style = BubuType.bodySm.copy(color = BubuColor.TextSecondary), maxLines = 1)
                if (st == PayStatus.REJECTED && !p.reason.isNullOrBlank()) Text(p.reason, style = BubuType.bodySm.copy(color = BubuColor.Danger), maxLines = 2)
            }
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(money(p.amountDzd), style = BubuType.priceSm.copy(color = when (st) { PayStatus.APPROVED -> BubuColor.Success; PayStatus.REJECTED -> BubuColor.TextSecondary; else -> BubuColor.Navy }), maxLines = 1)
                StatusBadge(payStatusLabel(st), payStatusTone(st))
            }
        }
    }
}

@Composable
fun payStatusLabel(s: PayStatus): String = stringResource(when (s) {
    PayStatus.APPROVED -> R.string.cp_status_approved; PayStatus.REJECTED -> R.string.cp_status_rejected; PayStatus.NEEDS_INFO -> R.string.cp_status_needs_info
    PayStatus.PENDING -> R.string.cp_status_pending; PayStatus.UNKNOWN -> R.string.cp_status_unknown
})

fun payStatusTone(s: PayStatus): BubuStatus = when (s) {
    PayStatus.APPROVED -> BubuStatus.Success; PayStatus.REJECTED -> BubuStatus.Danger; PayStatus.NEEDS_INFO -> BubuStatus.Burgundy
    PayStatus.PENDING -> BubuStatus.Warning; PayStatus.UNKNOWN -> BubuStatus.Neutral
}

@Composable
fun paymentTitle(method: String): String = stringResource(when (method) { "baridimob" -> R.string.gd_pm_baridimob_t; "chargily" -> R.string.gd_pm_chargily_t; else -> R.string.gd_pm_flexy_t })

// ============================================================================ D60 — unpaid commission (account restricted): why + the 3 steps
data class OverdueUi(
    val overdueDzd: Double = 0.0, val deadlineText: String? = null, val offline: Boolean = false,
    /** What can still be paid now; 0 = everything is already waiting for review. */
    val payableDzd: Double? = null, val underReviewDzd: Double = 0.0, val needsInfo: Boolean = false, val slaHours: Int = 24,
)

@Composable
fun CommissionOverdueContent(s: OverdueUi, onSettle: () -> Unit, onHistory: () -> Unit, onBack: () -> Unit, onAnswer: () -> Unit = {}) {
    val canPay = (s.payableDzd ?: s.overdueDzd) > 0.005
    NBDriverPage(
        title = "", onBack = onBack, backDescription = stringResource(R.string.gd_back),
        header = { BubuEnterItem(0) { NBStatusHeader("warning", stringResource(R.string.gd_overdue_title), tone = BubuTone.Danger) } },
        footer = {
            DriverOfflineStrip(s.offline)
            if (canPay) NBButton(stringResource(R.string.gd_settle_now), onSettle, style = BubuButtonStyle.Accent)
            NBButton(stringResource(R.string.cp_overdue_payments), onHistory, style = if (canPay) BubuButtonStyle.Glass else BubuButtonStyle.Primary, compact = canPay)
        }
    ) {
        if (s.needsInfo) BubuNoticeBanner(stringResource(R.string.cp_overdue_needs_info), BubuStatus.Burgundy, icon = "error", actionText = stringResource(R.string.cp_answer), onAction = onAnswer)
        else if (!canPay && s.underReviewDzd > 0.005) BubuNoticeBanner(stringResource(R.string.cp_overdue_waiting), BubuStatus.Info, icon = "hourglass_top")
        BubuEnterItem(1) {
            WhiteCard {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.gd_outstanding_balance), style = BubuType.body.copy(color = BubuColor.TextSecondary), modifier = Modifier.weight(1f))
                    StatusBadge(stringResource(R.string.gd_account_restricted), BubuStatus.Danger)
                }
                Text(money(s.overdueDzd), style = BubuType.display.copy(color = BubuColor.Danger, fontWeight = FontWeight.ExtraBold), modifier = Modifier.padding(vertical = 8.dp), maxLines = 1)
                if (s.deadlineText != null) Text(stringResource(R.string.gd_overdue_hint, s.deadlineText), style = BubuType.body.copy(color = BubuColor.TextSecondary))
            }
        }
        BubuEnterItem(2) {
            WhiteCard {
                Text(stringResource(R.string.dv_overdue_why_title), style = BubuType.label)
                Text(stringResource(R.string.dv_overdue_why_body), style = BubuType.bodyLg.copy(color = BubuColor.TextSecondary), modifier = Modifier.padding(top = 6.dp))
                Text(stringResource(R.string.cp_overdue_partial), style = BubuType.bodySm, modifier = Modifier.padding(top = 8.dp))
            }
        }
        BubuEnterItem(3) {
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
    }
}

// ============================================================================ D55 — pay commission: choose method
data class MethodOption(val key: String, val enabled: Boolean)

data class PayMethodUi(val amountDzd: Double = 0.0, val methods: List<MethodOption> = emptyList(), val selected: String? = null, val loading: Boolean = false, val error: String? = null, val noTarget: Boolean = false)

@Composable
fun CommissionMethodContent(s: PayMethodUi, onSelect: (String) -> Unit, onNext: () -> Unit, onBack: () -> Unit, onRetry: () -> Unit = {}) {
    NBDriverPage(
        title = stringResource(R.string.gd_pay_commission), onBack = onBack, backDescription = stringResource(R.string.gd_back),
        header = { NBStepBar(1, 3, stringResource(R.string.gd_step_of, 1, 3)) },
        footer = { NBButton(stringResource(R.string.gd_view_instructions), onNext, trailingIcon = "arrow_forward", enabled = s.selected != null && !s.noTarget) }
    ) {
        WhiteCard(padding = 20.dp) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.gd_amount_to_settle), style = BubuType.label.copy(color = BubuColor.TextSecondary), modifier = Modifier.weight(1f))
                Text(money(s.amountDzd), style = BubuType.heading.copy(color = BubuColor.Blue), maxLines = 1)
            }
        }
        if (s.noTarget) BubuNoticeBanner(stringResource(R.string.gd_pay_no_settlement), BubuStatus.Info, icon = "info")
        Text(stringResource(R.string.gd_select_method).uppercase(), style = BubuType.labelSm.copy(color = BubuColor.TextSecondary, letterSpacing = 0.5.sp))
        when {
            s.loading -> { SkeletonCard(); SkeletonCard() }
            s.error != null -> ErrorState(s.error, retryText = stringResource(R.string.gd_retry), onRetry = onRetry)
            s.methods.isEmpty() -> Text(stringResource(R.string.gd_no_methods), style = BubuType.body.copy(color = BubuColor.TextSecondary))
            else -> s.methods.forEach { m ->
                val sel = s.selected == m.key
                val shape = RoundedCornerShape(22.dp)
                Row(
                    Modifier.fillMaxWidth().bubuShadow(y = 8.dp, blur = 22.dp, shape = shape, color = BubuColor.ShadowNavy, alpha = 0.08f).clip(shape).background(Color.White)
                        .border(2.dp, if (sel) BubuColor.Navy else Color.Transparent, shape)
                        .pressScale({ if (m.enabled) onSelect(m.key) }).padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    val (icon, bg, fg) = when (m.key) {
                        "baridimob" -> Triple("account_balance", if (sel) BubuColor.Blue else BubuColor.LightBlue, if (sel) Color.White else BubuColor.Blue)
                        else -> Triple("storefront", BubuColor.LightBlue, BubuColor.Blue)
                    }
                    @Suppress("UNUSED_VARIABLE") val unused = bg to fg
                    BubuOrb(icon, 40.dp, active = sel)
                    Column(Modifier.weight(1f)) {
                        Text(paymentTitle(m.key), style = BubuType.section.copy(fontSize = androidx.compose.ui.unit.TextUnit(17f, androidx.compose.ui.unit.TextUnitType.Sp)))
                        Text(stringResource(if (m.key == "baridimob") R.string.gd_pm_baridimob_s else R.string.gd_pm_flexy_s), style = BubuType.body.copy(color = BubuColor.TextSecondary))
                        if (!m.enabled) Text(stringResource(R.string.gd_method_unavailable), style = BubuType.bodySm.copy(color = BubuColor.Danger))
                    }
                    if (sel) dz.kherja.app.ui.glass.LimeBadge("✓") else BubuRadio(false)
                }
            }
        }
    }
}

// ============================================================================ D56 — payment instructions (from GET .../payment-instructions): where to pay, what to write
data class InstrMethodUi(val method: String, val holder: String?, val account: String?, val copyAccount: String?, val copyAll: String?)

data class PayInstructionsUi(
    val methods: List<InstrMethodUi> = emptyList(), val selected: String? = null, val referenceCode: String = "", val payableDzd: Double = 0.0, val payBy: String? = null,
    val loading: Boolean = false, val error: String? = null, val offline: Boolean = false,
)

data class PayInstructionsActions(
    val onSelect: (String) -> Unit = {}, /** (what was copied, the exact string for the clipboard) */ val onCopy: (String, String) -> Unit = { _, _ -> },
    val onContinue: () -> Unit = {}, val onBack: () -> Unit = {}, val onRetry: () -> Unit = {},
)

@Composable
fun CommissionInstructionsContent(s: PayInstructionsUi, a: PayInstructionsActions) {
    val m = s.methods.firstOrNull { it.method == s.selected } ?: s.methods.firstOrNull()
    NBDriverPage(
        title = stringResource(R.string.cp_instr_title), onBack = a.onBack, backDescription = stringResource(R.string.gd_back), notice = { DriverOfflineStrip(s.offline) },
        header = { NBStepBar(2, 3, stringResource(R.string.gd_step_of, 2, 3)) },
        footer = { if (m != null) NBButton(stringResource(R.string.cp_instr_paid), a.onContinue, trailingIcon = "arrow_forward") }
    ) {
        when {
            s.loading -> { SkeletonCard(lines = 3); SkeletonCard() }
            s.error != null -> ErrorState(s.error, retryText = stringResource(R.string.gd_retry), onRetry = a.onRetry)
            m == null -> BubuNoticeBanner(stringResource(R.string.cp_instr_none), BubuStatus.Info, icon = "info")
            else -> {
                WhiteCard {
                    Text(stringResource(R.string.cp_instr_amount_label), style = BubuType.label.copy(color = BubuColor.TextSecondary))
                    Text(money(s.payableDzd), style = BubuType.display.copy(color = BubuColor.Blue), maxLines = 1, modifier = Modifier.padding(top = 4.dp))
                    if (s.payBy != null) Text(stringResource(R.string.cp_instr_pay_by, s.payBy), style = BubuType.bodySm, modifier = Modifier.padding(top = 4.dp))
                }
                // The one thing that makes the payment findable: huge, copyable, with the instruction.
                val shape = RoundedCornerShape(BubuRadius.Card)
                Column(Modifier.fillMaxWidth().clip(shape).background(BubuColor.WarningSoft).border(2.dp, BubuColor.Warning, shape).padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.cp_instr_ref_title), style = BubuType.label.copy(color = BubuColor.OnWarningSoft))
                    Text(s.referenceCode, style = BubuType.mono.copy(fontSize = androidx.compose.ui.unit.TextUnit(20f, androidx.compose.ui.unit.TextUnitType.Sp), fontWeight = androidx.compose.ui.text.font.FontWeight.Bold, color = BubuColor.Navy, textDirection = TextDirection.Ltr))
                    Text(stringResource(R.string.cp_instr_ref_note), style = BubuType.section.copy(color = BubuColor.OnWarningSoft))
                    Text(stringResource(R.string.cp_instr_ref_warn), style = BubuType.bodySm.copy(color = BubuColor.OnWarningSoft))
                    CopyButton(stringResource(R.string.cp_instr_ref_title)) { a.onCopy(s.referenceCode, s.referenceCode) }
                }
                if (s.methods.size > 1) BubuSegmentedTabs(s.methods.map { paymentTitle(it.method) }, s.methods.indexOf(m), { a.onSelect(s.methods[it].method) })
                WhiteCard {
                    Text(stringResource(if (m.method == "baridimob") R.string.cp_instr_baridimob else R.string.cp_instr_flexy), style = BubuType.section)
                    if (m.account != null) CopyRow(stringResource(if (m.method == "baridimob") R.string.cp_instr_rip else R.string.cp_instr_number), m.account, m.copyAccount ?: m.account, a.onCopy)
                    if (!m.holder.isNullOrBlank()) CopyRow(stringResource(R.string.cp_instr_holder), m.holder, m.holder, a.onCopy)
                    if (m.copyAll != null) NBButton(stringResource(R.string.cp_copy_all), { a.onCopy(m.copyAll, m.copyAll) }, style = BubuButtonStyle.Glass, compact = true, modifier = Modifier.padding(top = 12.dp))
                }
                Text(stringResource(R.string.cp_instr_after), style = BubuType.body.copy(color = BubuColor.TextSecondary))
            }
        }
    }
}

@Composable
private fun CopyRow(label: String, value: String, copyValue: String, onCopy: (String, String) -> Unit) {
    Column(Modifier.padding(top = 12.dp)) {
        Text(label, style = BubuType.bodySm)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(value, style = BubuType.mono.copy(fontSize = androidx.compose.ui.unit.TextUnit(18f, androidx.compose.ui.unit.TextUnitType.Sp), textDirection = TextDirection.Ltr), modifier = Modifier.weight(1f))
            CopyButton(label) { onCopy(value, copyValue) }
        }
    }
}

/** 48 dp pill that copies the exact string (the caller puts [copyValue] on the clipboard and shows a "Copied" toast). */
@Composable
private fun CopyButton(what: String, onClick: () -> Unit) {
    val d = stringResource(R.string.cp_copy_cd, what)
    Box(
        Modifier.heightIn(min = 48.dp).widthIn(min = 72.dp).clip(RoundedCornerShape(BubuRadius.Pill)).background(BubuColor.LightBlue)
            .pressScale(onClick).semantics { role = Role.Button; contentDescription = d }.padding(horizontal = 16.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) { Text(stringResource(R.string.cp_copy), style = BubuType.label.copy(color = BubuColor.OnLightBlue), maxLines = 1) }
}

// ============================================================================ D57 — amount + receipt number + proof
data class PayFormUi(
    val method: String = "baridimob", val payableDzd: Double = 0.0, val amountText: String = "", val reference: String = "",
    val proofName: String? = null, val proofBusy: Boolean = false, val proofProblem: ProofResult? = null,
    val submitting: Boolean = false, val error: PayError? = null, val showErrors: Boolean = false, val offline: Boolean = false,
)

data class PayFormActions(
    val onAmount: (String) -> Unit = {}, val onFullAmount: () -> Unit = {}, val onReference: (String) -> Unit = {},
    val onCamera: () -> Unit = {}, val onGallery: () -> Unit = {}, val onClearProof: () -> Unit = {}, val onSubmit: () -> Unit = {}, val onBack: () -> Unit = {},
)

@Composable
fun CommissionFormContent(s: PayFormUi, a: PayFormActions) {
    val amount = CommissionPay.checkAmount(s.amountText, s.payableDzd)
    val ref = CommissionPay.checkReference(s.reference)
    val amountErr = when (amount) {
        AmountCheck.Empty -> if (s.showErrors) stringResource(R.string.cp_err_amount_empty) else null
        AmountCheck.NotANumber -> stringResource(R.string.cp_err_amount_nan)
        AmountCheck.NotPositive -> stringResource(R.string.cp_err_amount_zero)
        is AmountCheck.TooHigh -> stringResource(R.string.cp_err_amount_high, money(amount.max))
        is AmountCheck.Ok -> null
    }
    val refErr = when (ref) { RefCheck.Empty -> if (s.showErrors) stringResource(R.string.cp_err_ref_empty) else null; RefCheck.Bad -> stringResource(R.string.cp_err_ref_bad); RefCheck.Ok -> null }
    val banner = s.error?.takeUnless { it is PayError.BadAmount || it is PayError.BadReference || it is PayError.ReferenceRequired || it is PayError.ProofRequired || (it is PayError.AmountTooHigh && it.message == null) }
    NBDriverPage(
        title = stringResource(R.string.cp_form_title), onBack = a.onBack, backDescription = stringResource(R.string.gd_back),
        header = { NBStepBar(3, 3, stringResource(R.string.gd_step_of, 3, 3)) },
        notice = { if (s.offline) BubuNoticeBanner(stringResource(R.string.cp_form_offline), BubuStatus.Warning, icon = "wifi_off") },
        footer = {
            if (banner != null) PayErrorBanner(banner)
            NBButton(stringResource(R.string.cp_form_submit), a.onSubmit, loading = s.submitting, enabled = !s.offline && !s.proofBusy, leadingIcon = "upload_file")
        }
    ) {
        WhiteCard {
            Text(paymentTitle(s.method), style = BubuType.label)
            Text(stringResource(R.string.cp_form_max, money(s.payableDzd)), style = BubuType.bodySm, modifier = Modifier.padding(top = 4.dp, bottom = 12.dp))
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                BubuTextField(s.amountText, a.onAmount, label = stringResource(R.string.cp_form_amount), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), error = amountErr)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                    DriverTextButton(stringResource(R.string.cp_use_full), a.onFullAmount)
                }
                if (amount is AmountCheck.Ok) Text(
                    if (amount.remainingAfter < 0.005) stringResource(R.string.cp_form_after_zero) else stringResource(R.string.cp_form_after, money(amount.remainingAfter)),
                    style = BubuType.label.copy(color = if (amount.remainingAfter < 0.005) BubuColor.Success else BubuColor.Navy)
                )
                BubuTextField(s.reference, a.onReference, label = stringResource(R.string.cp_form_ref), placeholder = stringResource(R.string.cp_form_ref_hint), error = refErr)
            }
        }
        WhiteCard {
            ProofPicker(s.proofName, s.proofBusy, s.proofProblem, s.showErrors && s.proofName == null, a.onCamera, a.onGallery, a.onClearProof)
        }
        Text(stringResource(R.string.cp_draft_saved), style = BubuType.bodySm)
    }
}

/** Camera + file buttons, the chosen file (with remove) and the accepted types. Shared by the pay form and the needs_info reply. */
@Composable
fun ProofPicker(name: String?, busy: Boolean, problem: ProofResult?, showRequired: Boolean, onCamera: () -> Unit, onGallery: () -> Unit, onClear: () -> Unit, title: String = stringResource(R.string.cp_form_proof)) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(title, style = BubuType.label)
        when {
            busy -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) { BubuSpinner(size = 18.dp); Text(stringResource(R.string.cp_proof_working), style = BubuType.body) }
            name != null -> BubuNoticeBanner(stringResource(R.string.cp_proof_attached, name), BubuStatus.Success, icon = "check_circle", actionText = stringResource(R.string.cp_proof_remove), onAction = onClear)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            NBButton(stringResource(R.string.cp_proof_camera), onCamera, style = BubuButtonStyle.Glass, leadingIcon = "photo_camera", compact = true, modifier = Modifier.weight(1f))
            NBButton(stringResource(R.string.cp_proof_gallery), onGallery, style = BubuButtonStyle.Glass, leadingIcon = "upload_file", compact = true, modifier = Modifier.weight(1f))
        }
        Text(stringResource(R.string.cp_proof_hint), style = BubuType.bodySm)
        when (problem) {
            ProofResult.WrongType -> BubuInlineError(stringResource(R.string.cp_proof_wrong_type))
            ProofResult.TooLarge -> BubuInlineError(stringResource(R.string.cp_proof_too_large))
            ProofResult.Unreadable -> BubuInlineError(stringResource(R.string.cp_proof_unreadable))
            else -> if (showRequired) BubuInlineError(stringResource(R.string.cp_proof_required))
        }
    }
}

@Composable
fun payErrorText(e: PayError): String = when (e) {
    PayError.Offline -> stringResource(R.string.cp_e_offline)
    PayError.Network -> stringResource(R.string.cp_e_network)
    PayError.Server -> stringResource(R.string.cp_e_server)
    is PayError.RateLimited -> e.retryAfterSec?.let { stringResource(R.string.cp_e_rate, ((it + 59) / 60).coerceAtLeast(1)) } ?: stringResource(R.string.cp_e_rate_unknown)
    PayError.DuplicateReference -> stringResource(R.string.cp_e_dup_ref)
    PayError.DuplicateProof -> stringResource(R.string.cp_e_dup_proof)
    PayError.TooManyPending -> stringResource(R.string.cp_e_too_many)
    PayError.AlreadySettled -> stringResource(R.string.cp_e_settled)
    PayError.NotNeedsInfo -> stringResource(R.string.cp_e_not_needs_info)
    PayError.NotFound -> stringResource(R.string.cp_e_not_found)
    is PayError.AmountTooHigh -> stringResource(R.string.cp_e_amount_high)
    PayError.BadAmount -> stringResource(R.string.cp_e_bad_amount)
    PayError.BadReference -> stringResource(R.string.cp_err_ref_bad)
    PayError.ReferenceRequired -> stringResource(R.string.cp_err_ref_empty)
    PayError.ProofRequired -> stringResource(R.string.cp_proof_required)
    PayError.MessageRequired -> stringResource(R.string.cp_e_message_required)
    is PayError.BadFile -> stringResource(R.string.cp_e_bad_file)
    PayError.StorageDown -> stringResource(R.string.cp_e_storage)
    is PayError.Other -> stringResource(R.string.cp_e_other)
}

@Composable
fun PayErrorBanner(e: PayError, modifier: Modifier = Modifier) {
    BubuNoticeBanner(payErrorText(e), if (e.transient) BubuStatus.Warning else BubuStatus.Danger, modifier, icon = if (e is PayError.Offline) "wifi_off" else if (e.transient) "warning" else "error")
}

// ============================================================================ payment status: timeline, needs_info reply, rejection, receipt entry
data class ReplyUi(
    val message: String = "", val proofName: String? = null, val proofBusy: Boolean = false, val proofProblem: ProofResult? = null,
    val submitting: Boolean = false, val error: PayError? = null,
)

data class PaymentDetailUi(
    val payment: CommissionPayment? = null, val loading: Boolean = false, val error: String? = null, val offline: Boolean = false,
    val nowMs: Long = 0L, val slaHours: Int = 24, val reply: ReplyUi = ReplyUi(),
)

data class PaymentDetailActions(
    val onBack: () -> Unit = {}, val onRetry: () -> Unit = {}, val onReplyMessage: (String) -> Unit = {},
    val onReplyCamera: () -> Unit = {}, val onReplyGallery: () -> Unit = {}, val onReplyClearProof: () -> Unit = {}, val onSendReply: () -> Unit = {},
    val onResubmit: () -> Unit = {}, val onReceipt: () -> Unit = {},
)

@Composable
fun rejectCodeText(code: String?): String? = when (code) {
    "proof_unreadable" -> stringResource(R.string.cp_rc_proof_unreadable); "amount_mismatch" -> stringResource(R.string.cp_rc_amount_mismatch)
    "reference_not_found" -> stringResource(R.string.cp_rc_reference_not_found); "wrong_recipient" -> stringResource(R.string.cp_rc_wrong_recipient)
    "duplicate_proof" -> stringResource(R.string.cp_rc_duplicate_proof); "suspected_fraud" -> stringResource(R.string.cp_rc_suspected_fraud)
    "other" -> stringResource(R.string.cp_rc_other); "info_timeout" -> stringResource(R.string.cp_rc_info_timeout)
    else -> null
}

private fun localStamp(iso: String?): String = listOf(isoDate(iso), isoTime(iso)).filter { it.isNotBlank() }.joinToString(" ")

@Composable
private fun ageText(minutes: Long): String = when {
    minutes < 60 -> stringResource(R.string.cp_age_min, minutes.toInt().coerceAtLeast(1))
    minutes < 48 * 60 -> stringResource(R.string.cp_age_h, (minutes / 60).toInt())
    else -> stringResource(R.string.cp_age_d, (minutes / 1440).toInt())
}

@Composable
fun PaymentDetailContent(s: PaymentDetailUi, a: PaymentDetailActions) {
    val p = s.payment
    val st = p?.payStatus ?: PayStatus.PENDING
    val head: (@Composable ColumnScope.() -> Unit)? = if (p == null) null else ({
        val (icon, tone) = when (st) {
            PayStatus.APPROVED -> "check_circle" to BubuTone.Success; PayStatus.REJECTED -> "error" to BubuTone.Danger
            PayStatus.NEEDS_INFO -> "help" to BubuTone.Danger; PayStatus.PENDING -> "hourglass_top" to BubuTone.Warning; PayStatus.UNKNOWN -> "info" to BubuTone.Neutral
        }
        BubuEnterItem(0) {
            NBStatusHeader(
                icon, payStatusLabel(st), tone = tone,
                body = when (st) {
                    PayStatus.APPROVED -> stringResource(R.string.cp_pd_approved_body); PayStatus.REJECTED -> stringResource(R.string.cp_pd_rejected_body)
                    PayStatus.NEEDS_INFO -> stringResource(R.string.cp_pd_needs_info_body); PayStatus.PENDING -> stringResource(R.string.cp_pd_pending_body, s.slaHours)
                    PayStatus.UNKNOWN -> stringResource(R.string.cp_pd_unknown_body)
                }
            )
        }
    })
    NBDriverPage(
        title = stringResource(R.string.cp_pd_title), onBack = a.onBack, backDescription = stringResource(R.string.gd_back), notice = { DriverOfflineStrip(s.offline) }, header = head,
        footer = {
            when {
                p == null -> Unit
                st == PayStatus.NEEDS_INFO && p.canRespondNow() -> {
                    s.reply.error?.let { PayErrorBanner(it) }
                    NBButton(stringResource(R.string.cp_pd_reply_send), a.onSendReply, loading = s.reply.submitting, enabled = !s.offline && !s.reply.proofBusy)
                }
                st == PayStatus.APPROVED -> NBButton(stringResource(R.string.cp_pd_view_receipt), a.onReceipt, leadingIcon = "receipt_long")
                st == PayStatus.REJECTED -> NBButton(stringResource(R.string.cp_pd_resubmit), a.onResubmit, leadingIcon = "refresh")
            }
        }
    ) {
        when {
            p == null && s.loading -> { SkeletonCard(lines = 3); SkeletonCard() }
            p == null -> ErrorState(s.error ?: stringResource(R.string.cp_e_not_found), retryText = stringResource(R.string.gd_retry), onRetry = a.onRetry)
            else -> {
                val age = CommissionPay.minutesSince(p.createdAtLocal, s.nowMs)
                if (st == PayStatus.PENDING && age != null) {
                    if (CommissionPay.slaBreached(age, s.slaHours)) BubuNoticeBanner(stringResource(R.string.cp_pd_sla_over, s.slaHours), BubuStatus.Info, icon = "schedule")
                    else Text(stringResource(R.string.cp_pd_age, ageText(age)), style = BubuType.bodySm, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                }
                if (st == PayStatus.NEEDS_INFO) NeedsInfoCard(p, s, a)
                if (st == PayStatus.REJECTED) WhiteCard {
                    Text(stringResource(R.string.cp_pd_why_rejected), style = BubuType.label)
                    rejectCodeText(p.rejectionCode)?.let { Text(it, style = BubuType.bodyLg, modifier = Modifier.padding(top = 6.dp)) }
                    if (!p.rejectionReason.isNullOrBlank()) Text(p.rejectionReason, style = BubuType.bodyLg.copy(color = BubuColor.TextSecondary), modifier = Modifier.padding(top = 6.dp))
                }
                WhiteCard {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        LabeledAmountRow(stringResource(R.string.gd_amount_dzd), money(p.amountDzd), bold = true)
                        LabeledAmountRow(stringResource(R.string.gd_method), paymentTitle(p.method))
                        p.reference?.takeIf { it.isNotBlank() }?.let { LabeledAmountRow(stringResource(R.string.cp_pd_receipt_ref), it) }
                        p.settlementReferenceCode?.takeIf { it.isNotBlank() }?.let { LabeledAmountRow(stringResource(R.string.cp_pd_ref_code), it) }
                        localStamp(p.createdAtLocal ?: p.createdAt).takeIf { it.isNotBlank() }?.let { LabeledAmountRow(stringResource(R.string.cp_pd_submitted), it) }
                        localStamp(p.reviewedAtLocal ?: p.reviewedAt).takeIf { it.isNotBlank() }?.let { LabeledAmountRow(stringResource(R.string.cp_pd_reviewed), it) }
                    }
                }
                WhiteCard {
                    Text(stringResource(R.string.cp_pd_timeline), style = BubuType.label)
                    Column(Modifier.padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) { PaymentTimeline.build(p).forEach { TimelineRow(it) } }
                }
            }
        }
    }
}

private fun CommissionPayment.canRespondNow() = payStatus == PayStatus.NEEDS_INFO

@Composable
private fun NeedsInfoCard(p: CommissionPayment, s: PaymentDetailUi, a: PaymentDetailActions) {
    WhiteCard {
        Text(stringResource(R.string.cp_pd_question), style = BubuType.label.copy(color = BubuColor.Danger))
        Text(p.infoQuestion ?: "", style = BubuType.bodyLg, modifier = Modifier.padding(top = 6.dp))
        localStamp(p.infoExpiresAtLocal).takeIf { it.isNotBlank() }?.let { Text(stringResource(R.string.cp_pd_expires, it), style = BubuType.bodySm, modifier = Modifier.padding(top = 8.dp)) }
        Spacer(Modifier.height(16.dp))
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            BubuTextField(s.reply.message, a.onReplyMessage, label = stringResource(R.string.cp_pd_reply), placeholder = stringResource(R.string.cp_pd_reply_hint), singleLine = false, minHeight = 120.dp)
            ProofPicker(s.reply.proofName, s.reply.proofBusy, s.reply.proofProblem, false, a.onReplyCamera, a.onReplyGallery, a.onReplyClearProof, title = stringResource(R.string.cp_pd_reply_proof))
        }
    }
}

@Composable
private fun TimelineRow(e: TimelineEntry) {
    val (icon, color, titleRes) = when (e.kind) {
        "submitted" -> Triple("upload_file", BubuColor.Blue, R.string.cp_tl_submitted)
        "review" -> Triple("hourglass_top", BubuColor.Warning, R.string.cp_tl_review)
        "info_requested" -> Triple("help", BubuColor.Danger, R.string.cp_tl_info_requested)
        "info_provided" -> Triple("chat", BubuColor.Blue, R.string.cp_tl_info_provided)
        "approved" -> Triple("check_circle", BubuColor.Success, R.string.cp_tl_approved)
        "rejected" -> Triple("cancel", BubuColor.Danger, R.string.cp_tl_rejected)
        "expired" -> Triple("schedule", BubuColor.TextSecondary, R.string.cp_tl_expired)
        else -> Triple("info", BubuColor.TextSecondary, R.string.cp_tl_unknown)
    }
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.Top) {
        Box(Modifier.size(32.dp).clip(CircleShape).background(color.copy(alpha = if (e.current) 0.22f else 0.10f)).let { if (e.current) it.border(2.dp, color, CircleShape) else it }, contentAlignment = Alignment.Center) { BubuIcon(icon, size = 18.dp, tint = color) }
        Column(Modifier.weight(1f)) {
            Text(stringResource(titleRes), style = if (e.current) BubuType.label else BubuType.bodyLg)
            localStamp(e.whenLocal).takeIf { it.isNotBlank() }?.let { Text(it, style = BubuType.bodySm) }
            e.message?.let { Text(it, style = BubuType.body.copy(color = BubuColor.TextSecondary), modifier = Modifier.padding(top = 2.dp)) }
        }
    }
}

// ============================================================================ receipt (approved payment, or the week's approved payments)
data class ReceiptRowUi(val method: String, val amountDzd: Double, val reference: String?, val approvedAt: String?, val receiptNo: String? = null)

data class ReceiptUi(
    val receiptNo: String = "", val week: String = "", val rows: List<ReceiptRowUi> = emptyList(),
    val dueDzd: Double = 0.0, val paidDzd: Double = 0.0, val leftDzd: Double = 0.0, val fullyPaid: Boolean = false,
    val loading: Boolean = false, val error: String? = null, val offline: Boolean = false,
)

data class ReceiptActions(val onBack: () -> Unit = {}, val onRetry: () -> Unit = {}, val onShare: () -> Unit = {}, val onCopy: () -> Unit = {})

@Composable
fun ReceiptContent(s: ReceiptUi, a: ReceiptActions) {
    NBDriverPage(
        title = stringResource(R.string.cp_receipt_title), onBack = a.onBack, backDescription = stringResource(R.string.gd_back), notice = { DriverOfflineStrip(s.offline) },
        header = if (s.loading && s.rows.isEmpty() || s.error != null && s.rows.isEmpty()) null else ({
            BubuEnterItem(0) { NBStatusHeader("check_circle", stringResource(R.string.cp_status_approved), body = if (s.fullyPaid) stringResource(R.string.cp_receipt_full) else null, tone = BubuTone.Success) }
        }),
        footer = { if (s.rows.isNotEmpty()) { NBButton(stringResource(R.string.cp_receipt_share), a.onShare, leadingIcon = "share"); NBButton(stringResource(R.string.cp_receipt_copy), a.onCopy, style = BubuButtonStyle.Glass, compact = true) } }
    ) {
        when {
            s.loading && s.rows.isEmpty() -> { SkeletonCard(lines = 3); SkeletonCard() }
            s.error != null && s.rows.isEmpty() -> ErrorState(s.error, retryText = stringResource(R.string.gd_retry), onRetry = a.onRetry)
            else -> {
                WhiteCard {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        LabeledAmountRow(stringResource(R.string.cp_receipt_no), s.receiptNo, bold = true)
                        if (s.week.isNotBlank()) LabeledAmountRow(stringResource(R.string.cp_receipt_week), s.week)
                    }
                }
                WhiteCard {
                    Text(stringResource(R.string.cp_receipt_payments), style = BubuType.label)
                    Column(Modifier.padding(top = 10.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        s.rows.forEach { r ->
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                LabeledAmountRow(paymentTitle(r.method), money(r.amountDzd), valueColor = BubuColor.Success, bold = true)
                                listOfNotNull(r.reference?.takeIf { it.isNotBlank() }?.let { "#$it" }, r.approvedAt?.let { localStamp(it) }?.takeIf { it.isNotBlank() }?.let { stringResource(R.string.cp_receipt_approved_at) + " " + it })
                                    .takeIf { it.isNotEmpty() }?.let { Text(it.joinToString(" • "), style = BubuType.bodySm) }
                            }
                        }
                    }
                }
                WhiteCard {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        LabeledAmountRow(stringResource(R.string.cp_receipt_week_total), money(s.dueDzd))
                        LabeledAmountRow(stringResource(R.string.cp_receipt_paid_so_far), money(s.paidDzd), valueColor = BubuColor.Success)
                        LabeledAmountRow(stringResource(R.string.cp_receipt_left), money(s.leftDzd), bold = true, valueColor = if (s.leftDzd > 0.005) BubuColor.Danger else BubuColor.Navy)
                    }
                }
            }
        }
    }
}

// ============================================================================ D61 — settlement history: weeks with partial payments + remaining, and every payment
data class SettlementRowUi(
    val id: String, val range: String, val dueDzd: Double, val outstandingDzd: Double, val status: String,
    val paidDzd: Double = 0.0, val referenceCode: String? = null, val payableDzd: Double = 0.0, val payments: List<PaymentRowUi> = emptyList(), val hasApproved: Boolean = false,
)

data class SettlementHistoryUi(
    val payments: List<PaymentRowUi> = emptyList(), val settlements: List<SettlementRowUi> = emptyList(), val tab: Int = 0,
    val loading: Boolean = false, val error: String? = null, val offline: Boolean = false,
)

@Composable
fun SettlementHistoryContent(
    s: SettlementHistoryUi, onTab: (Int) -> Unit, onBack: () -> Unit, onRetry: () -> Unit, onPayment: (PaymentRowUi) -> Unit = {},
    onPay: (String) -> Unit = {}, onReceipt: (String) -> Unit = {},
) {
    NBDriverPage(
        title = stringResource(R.string.gd_settlement_history), onBack = onBack, backDescription = stringResource(R.string.gd_back), notice = { DriverOfflineStrip(s.offline) },
        header = { NBDarkTabs(listOf(stringResource(R.string.gd_payments), stringResource(R.string.gd_weeks)), s.tab, onTab) }
    ) {
        when {
            s.loading && s.payments.isEmpty() && s.settlements.isEmpty() -> { SkeletonCard(); SkeletonCard(); SkeletonCard() }
            s.error != null && s.payments.isEmpty() && s.settlements.isEmpty() -> ErrorState(s.error, retryText = stringResource(R.string.gd_retry), onRetry = onRetry)
            s.tab == 0 -> if (s.payments.isEmpty()) EmptyState(stringResource(R.string.gd_no_settlements)) else s.payments.forEach { p -> PaymentCard(p, onClick = { onPayment(p) }) }
            else -> if (s.settlements.isEmpty()) EmptyState(stringResource(R.string.gd_no_weeks)) else s.settlements.forEach { w -> WeekCard(w, onPayment, onPay, onReceipt) }
        }
    }
}

@Composable
private fun WeekCard(w: SettlementRowUi, onPayment: (PaymentRowUi) -> Unit, onPay: (String) -> Unit, onReceipt: (String) -> Unit) {
    val reserved = (w.outstandingDzd - w.payableDzd).coerceAtLeast(0.0)
    GlassCard(Modifier.fillMaxWidth(), contentPadding = 16.dp) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(w.range, style = BubuType.section.copy(fontSize = androidx.compose.ui.unit.TextUnit(17f, androidx.compose.ui.unit.TextUnitType.Sp)), modifier = Modifier.weight(1f))
            StatusBadge(
                stringResource(when (w.status) { "paid" -> R.string.gd_wk_paid; "overdue" -> R.string.gd_wk_overdue; "partially_paid" -> R.string.gd_wk_partial; "waived" -> R.string.gd_wk_waived; else -> R.string.gd_wk_due }),
                when (w.status) { "paid", "waived" -> BubuStatus.Success; "overdue" -> BubuStatus.Danger; else -> BubuStatus.Warning }
            )
        }
        Text(stringResource(R.string.cp_h_paid_of, money(w.paidDzd), money(w.dueDzd)), style = BubuType.body, modifier = Modifier.padding(top = 8.dp))
        val frac = if (w.dueDzd > 0.005) (w.paidDzd / w.dueDzd).toFloat().coerceIn(0f, 1f) else 0f
        Box(Modifier.padding(vertical = 8.dp).fillMaxWidth().height(6.dp).clip(RoundedCornerShape(BubuRadius.Pill)).background(BubuColor.SurfaceLow)) {
            Box(Modifier.fillMaxWidth(frac).height(6.dp).background(BubuColor.Success))
        }
        if (w.outstandingDzd > 0.005) Text(stringResource(R.string.cp_h_left, money(w.outstandingDzd)), style = BubuType.label.copy(color = BubuColor.Danger))
        if (reserved > 0.005) Text(stringResource(R.string.cp_h_waiting, money(reserved)), style = BubuType.bodySm)
        if (!w.referenceCode.isNullOrBlank()) Text(stringResource(R.string.cp_h_ref, w.referenceCode), style = BubuType.bodySm.copy(textDirection = TextDirection.Ltr), modifier = Modifier.padding(top = 4.dp))
        if (w.payments.isNotEmpty()) Column(Modifier.padding(top = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { w.payments.forEach { PaymentCard(it, onClick = { onPayment(it) }) } }
        if (w.payableDzd > 0.005 || w.hasApproved) Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (w.payableDzd > 0.005) NBButton(stringResource(R.string.cp_h_pay), { onPay(w.id) }, compact = true, modifier = Modifier.weight(1f))
            if (w.hasApproved) NBButton(stringResource(R.string.cp_h_receipt), { onReceipt(w.id) }, style = BubuButtonStyle.Glass, compact = true, leadingIcon = "receipt_long", modifier = Modifier.weight(1f))
        }
    }
}
