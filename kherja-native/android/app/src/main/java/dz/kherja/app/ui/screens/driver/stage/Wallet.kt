package dz.kherja.app.ui.screens.driver.stage

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dz.kherja.app.R
import dz.kherja.app.data.model.*
import dz.kherja.app.ui.glass.*
import dz.kherja.app.ui.glass.motion.AnimatedAmount
import dz.kherja.app.ui.glass.motion.BubuEnterItem
import dz.kherja.app.ui.viewmodel.Loaded

// =====================================================================================================================
// Driver wallet (design/WALLET_V3.md, DRIVER_PAGES_V3.md section 3): home, top-up, top-up history and status, transactions, blocked state.
// Every number comes from the server (WalletSummary / ledger / packages). The per-ride fee amount is written nowhere in these screens.
// =====================================================================================================================

enum class LoadPhase { LOADING, ERROR, OFFLINE, CONTENT }

fun phaseOf(l: Loaded<*>): LoadPhase = when {
    l.value != null -> LoadPhase.CONTENT
    l.loading -> LoadPhase.LOADING
    l.error is DriverApiError.Offline -> LoadPhase.OFFLINE
    l.error != null -> LoadPhase.ERROR
    else -> LoadPhase.LOADING
}

@Composable
internal fun walletErrorText(e: DriverApiError?): String? = when (e) {
    null -> null
    DriverApiError.Offline -> stringResource(R.string.dp_err_offline)
    DriverApiError.Network -> stringResource(R.string.dp_err_network)
    is DriverApiError.Http -> when {
        e.status == 429 -> stringResource(R.string.dp_err_rate)
        e.status == 413 -> stringResource(R.string.dp_err_too_big)
        e.status == 400 && !e.message.isNullOrBlank() -> e.message
        else -> stringResource(R.string.dp_err_generic)
    }
    else -> stringResource(R.string.dp_err_generic)
}

/** Signed amount with the number kept left-to-right inside Arabic text: "+625 DA", "-31 DA". */
@Composable
internal fun signedMoney(v: Double): String {
    val lang = bubuLang()
    val cents = Math.round(v * 100)
    val sign = if (cents > 0) "+" else if (cents < 0) "-" else ""
    return "⁦" + sign + BubuFormat.exact(Math.abs(v), lang) + "⁩" + " " + BubuFormat.currency(lang)
}

@Composable
internal fun ridesText(n: Int): String = pluralStringResource(R.plurals.dp_rides_n, n, n)

/** dd/MM/yyyy from an ISO timestamp, no time-zone shift (the date the server wrote); "" when unreadable. */
fun shortDate(iso: String?): String {
    val d = iso?.take(10) ?: return ""
    if (d.length != 10 || d[4] != '-' || d[7] != '-') return ""
    return d.substring(8, 10) + "/" + d.substring(5, 7) + "/" + d.substring(0, 4)
}

@Composable
private fun txLabel(l: WalletLedgerLine): String = stringResource(when (l.kind) {
    "topup" -> R.string.dp_tx_topup; "ride_fee" -> R.string.dp_tx_ride_fee; "refund" -> R.string.dp_tx_refund; "adjustment" -> R.string.dp_tx_adjustment; else -> R.string.dp_tx_other
})

@Composable
private fun PhaseBody(phase: LoadPhase, onRetry: () -> Unit, skeletonLines: Int = 3, content: @Composable ColumnScope.() -> Unit) {
    when (phase) {
        LoadPhase.LOADING -> Column(verticalArrangement = Arrangement.spacedBy(12.dp)) { SkeletonCard(lines = skeletonLines); SkeletonCard(lines = 2) }
        LoadPhase.ERROR -> ErrorState(stringResource(R.string.dp_err_generic), body = stringResource(R.string.dp_err_generic_body), retryText = stringResource(R.string.dp_retry), onRetry = onRetry)
        LoadPhase.OFFLINE -> ErrorState(stringResource(R.string.dp_err_offline), body = stringResource(R.string.dp_err_offline_body), retryText = stringResource(R.string.dp_retry), onRetry = onRetry)
        LoadPhase.CONTENT -> Column(verticalArrangement = Arrangement.spacedBy(14.dp), content = content)
    }
}

// ---------------------------------------------------------------------------------------------------------------- home
data class WalletHomeUi(
    val phase: LoadPhase = LoadPhase.CONTENT, val summary: WalletSummary? = null,
    val recent: List<WalletLedgerLine> = emptyList(), val recentPhase: LoadPhase = LoadPhase.CONTENT, val offline: Boolean = false,
)
data class WalletHomeActions(val onBack: () -> Unit = {}, val onTopUp: () -> Unit = {}, val onTopups: () -> Unit = {}, val onTransactions: () -> Unit = {}, val onRetry: () -> Unit = {}, val onMethods: () -> Unit = {})

@Composable
fun WalletHomeContent(ui: WalletHomeUi, a: WalletHomeActions) {
    StagePage(
        title = stringResource(R.string.dp_wallet_title), onBack = a.onBack, eyebrow = stringResource(R.string.dp_wallet_eyebrow),
        notice = { if (ui.offline) StageNotice(stringResource(R.string.dp_offline_strip), icon = "wifi_off") },
    ) {
        PhaseBody(ui.phase, a.onRetry) {
            val s = ui.summary ?: WalletSummary()
            BubuEnterItem(0) { BalanceCard(s, a.onTopUp) }
            if (s.blocked) BubuEnterItem(1) { WalletBlockedNotice(a.onTopUp) }
            if (s.pendingTopupDzd > 0.0) BubuEnterItem(1) { PendingNotice(s.pendingTopupDzd, a.onTopups) }
            BubuEnterItem(2) { LinkRow(stringResource(R.string.dp_pay_methods), "payments", a.onMethods) }
            BubuEnterItem(3) { LinkRow(stringResource(R.string.dp_my_topups), "history", a.onTopups) }
            BubuEnterItem(4) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(R.string.dp_history), style = BubuType.heading.copy(fontSize = 20.sp, color = BubuColor.Ink), modifier = Modifier.weight(1f))
                        if (ui.recent.isNotEmpty()) Box(Modifier.heightIn(min = 48.dp).pressScale(a.onTransactions), contentAlignment = Alignment.Center) { Text(stringResource(R.string.dp_see_all), style = StageLabel.copy(color = BubuColor.Electric, fontWeight = FontWeight.Bold)) }
                    }
                    when {
                        ui.recentPhase == LoadPhase.LOADING -> SkeletonCard(lines = 2)
                        ui.recentPhase == LoadPhase.CONTENT && ui.recent.isEmpty() -> Text(stringResource(R.string.dp_history_empty), style = StageBodyMuted)
                        ui.recentPhase == LoadPhase.CONTENT -> StageCard(tint = false) { ui.recent.take(3).forEachIndexed { i, l -> if (i > 0) HairlineDivider(); TxRow(l) } }
                        else -> Text(stringResource(R.string.dp_history_failed), style = StageBodyMuted)
                    }
                }
            }
        }
    }
}

@Composable
private fun HairlineDivider() { Box(Modifier.fillMaxWidth().height(1.dp).background(BubuColor.Lavender)) }

@Composable
private fun BalanceCard(s: WalletSummary, onTopUp: () -> Unit) {
    val shape = RoundedCornerShape(28.dp)
    val lang = bubuLang()
    Column(Modifier.fillMaxWidth().clip(shape).background(BubuGradient.walletCard()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(stringResource(R.string.dp_balance), style = StageBody.copy(color = BubuColor.Lilac, fontWeight = FontWeight.Medium))
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AnimatedAmount(s.balanceDzd, BubuFormat.exact(s.balanceDzd, lang), BubuType.displayLg.copy(fontSize = 42.sp, lineHeight = 46.sp, color = Color.White, fontFeatureSettings = "tnum"), Modifier.alignByBaseline())
            Text(BubuFormat.currency(lang), style = BubuType.heading.copy(color = BubuColor.Lilac, fontSize = 22.sp), modifier = Modifier.alignByBaseline().padding(bottom = 2.dp))
        }
        Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.weight(1f).clip(RoundedCornerShape(999.dp)).background(Color.White.copy(alpha = 0.16f)).padding(horizontal = 14.dp, vertical = 8.dp)) {
                Text(pluralStringResource(R.plurals.dp_rides_left, s.ridesLeft, s.ridesLeft), style = StageBody.copy(color = Color.White, fontWeight = FontWeight.SemiBold), maxLines = 2)
            }
            StageButton(stringResource(R.string.dp_top_up), onTopUp, fill = false, kind = StageButtonKind.Lime)
        }
    }
}

/** Blocked state (dashboard and wallet): the driver cannot go online until a top-up is approved. */
@Composable
fun WalletBlockedNotice(onTopUp: () -> Unit, modifier: Modifier = Modifier) {
    StageNotice(stringResource(R.string.dp_blocked_msg), modifier, danger = true, icon = "warning", actionText = stringResource(R.string.dp_top_up), onAction = onTopUp)
}

@Composable
private fun PendingNotice(amount: Double, onClick: () -> Unit) {
    val shape = RoundedCornerShape(20.dp)
    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).clip(shape).background(BubuColor.WarningSoft).pressScale(onClick).padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        BubuIcon("hourglass_top", size = 22.dp, tint = BubuColor.OnWarningSoft)
        Text(stringResource(R.string.dp_pending_amount, money(amount)), style = StageBody.copy(color = BubuColor.OnWarningSoft, fontWeight = FontWeight.SemiBold), modifier = Modifier.weight(1f), maxLines = 3)
    }
}

@Composable
private fun LinkRow(text: String, icon: String, onClick: () -> Unit) {
    val shape = RoundedCornerShape(20.dp)
    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).clip(shape).background(BubuColor.Tint).border(1.dp, BubuColor.Lavender, shape).pressScale(onClick).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        BubuIcon(icon, size = 22.dp, tint = BubuColor.Electric)
        Text(text, style = StageLabel, modifier = Modifier.weight(1f), maxLines = 2)
        BubuIcon("chevron_right", size = 22.dp, tint = BubuColor.TextSecondary, mirror = true)
    }
}

@Composable
private fun TxRow(l: WalletLedgerLine) {
    val plus = l.amountDzd >= 0
    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(Modifier.size(40.dp).clip(CircleShape).background(if (plus) BubuColor.Lavender else BubuColor.Tint), contentAlignment = Alignment.Center) {
            BubuIcon(if (plus) "add" else "remove", size = 20.dp, tint = if (plus) BubuColor.Electric else BubuColor.StageDeep)
        }
        Column(Modifier.weight(1f)) {
            Text(txLabel(l), style = StageLabel, maxLines = 2)
            val d = shortDate(l.createdAt)
            if (d.isNotEmpty()) Text(d, style = StageBodyMuted.copy(fontSize = 14.sp, lineHeight = 20.sp))
        }
        Text(signedMoney(l.amountDzd), style = StageLabel.copy(color = if (plus) BubuColor.Success else BubuColor.Ink, fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum"), maxLines = 1)
    }
}

// ---------------------------------------------------------------------------------------------------------------- transactions
data class TransactionsUi(val phase: LoadPhase = LoadPhase.CONTENT, val lines: List<WalletLedgerLine> = emptyList(), val hasMore: Boolean = false, val offline: Boolean = false)

@Composable
fun TransactionsContent(ui: TransactionsUi, onBack: () -> Unit, onRetry: () -> Unit, onMore: () -> Unit) {
    StagePage(stringResource(R.string.dp_tx_title), onBack, eyebrow = stringResource(R.string.dp_wallet_eyebrow), notice = { if (ui.offline) StageNotice(stringResource(R.string.dp_offline_strip), icon = "wifi_off") }) {
        PhaseBody(ui.phase, onRetry) {
            if (ui.lines.isEmpty()) EmptyState(stringResource(R.string.dp_tx_empty), body = stringResource(R.string.dp_tx_empty_body))
            else {
                WalletLedgerLogic.grouped(ui.lines).forEach { (day, rows) ->
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        if (day.isNotEmpty()) StageEyebrow(shortDate(day), color = BubuColor.Electric)
                        StageCard(tint = false) { rows.forEachIndexed { i, l -> if (i > 0) HairlineDivider(); TxRow(l) } }
                    }
                }
                if (ui.hasMore) StageButton(stringResource(R.string.dp_load_more), onMore, kind = StageButtonKind.Glass)
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------------------------- top-up
data class TopUpUi(
    val phase: LoadPhase = LoadPhase.CONTENT, val packages: List<WalletPackage> = emptyList(), val methods: List<InstructionMethod> = emptyList(), val steps: List<String> = emptyList(),
    val packageId: String? = null, val custom: String = "", val method: String? = null, val reference: String = "", val proofName: String? = null,
    val submitting: Boolean = false, val errorText: String? = null, val showErrors: Boolean = false, val offline: Boolean = false,
)
data class TopUpActions(
    val onBack: () -> Unit = {}, val onPackage: (String?) -> Unit = {}, val onCustom: (String) -> Unit = {}, val onMethod: (String) -> Unit = {}, val onReference: (String) -> Unit = {},
    val onCamera: () -> Unit = {}, val onGallery: () -> Unit = {}, val onRemoveProof: () -> Unit = {}, val onSubmit: () -> Unit = {}, val onRetry: () -> Unit = {}, val onHelp: () -> Unit = {},
)

@Composable
private fun methodName(m: String) = stringResource(if (m == "flexy") R.string.dp_method_flexy else R.string.dp_method_baridi)

@Composable
fun TopUpContent(ui: TopUpUi, a: TopUpActions) {
    val amount = WalletTopupRules.amount(ui.packages.firstOrNull { it.id == ui.packageId }, ui.custom)
    val customBad = ui.custom.isNotEmpty() && WalletTopupRules.customAmount(ui.custom) == null
    StagePage(
        title = stringResource(R.string.dp_topup_title), onBack = a.onBack, onHelp = a.onHelp, eyebrow = stringResource(R.string.dp_wallet_eyebrow),
        notice = { if (ui.offline) StageNotice(stringResource(R.string.dp_offline_strip), icon = "wifi_off") },
        footer = if (ui.phase == LoadPhase.CONTENT) ({
            if (ui.errorText != null) BubuInlineError(ui.errorText)
            StageButton(
                if (amount != null) stringResource(R.string.dp_send_topup_amount, money(amount.toDouble())) else stringResource(R.string.dp_send_topup), a.onSubmit,
                enabled = WalletTopupRules.canSubmit(amount, ui.method, ui.proofName != null) && !ui.offline, loading = ui.submitting,
            )
        }) else null,
    ) {
        PhaseBody(ui.phase, a.onRetry, skeletonLines = 4) {
            // 1. amount
            Text(stringResource(R.string.dp_choose_amount), style = BubuType.heading.copy(fontSize = 20.sp, color = BubuColor.Ink))
            if (ui.packages.isEmpty()) Text(stringResource(R.string.dp_no_packages), style = StageBodyMuted)
            ui.packages.forEach { p ->
                StageChoiceRow(stringResource(R.string.dp_pkg_line, money(p.priceDzd), ridesText(p.rides)), ui.packageId == p.id, { a.onPackage(if (ui.packageId == p.id) null else p.id) })
            }
            BubuTextField(
                ui.custom, a.onCustom, label = stringResource(R.string.dp_custom_amount), placeholder = stringResource(R.string.dp_custom_hint),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                error = if (customBad) stringResource(R.string.dp_custom_range, WalletTopupRules.MIN_CUSTOM_DZD, WalletTopupRules.MAX_CUSTOM_DZD) else if (ui.showErrors && amount == null) stringResource(R.string.dp_amount_required) else null,
            )
            // 2. method
            Text(stringResource(R.string.dp_choose_method), style = BubuType.heading.copy(fontSize = 20.sp, color = BubuColor.Ink), modifier = Modifier.padding(top = 6.dp))
            if (ui.methods.isEmpty()) Text(stringResource(R.string.dp_no_methods), style = StageBodyMuted)
            ui.methods.forEach { m -> StageChoiceRow(methodName(m.method), ui.method == m.method, { a.onMethod(m.method) }, sub = m.holder) }
            if (ui.showErrors && ui.method == null) Text(stringResource(R.string.dp_method_required), style = StageBody.copy(color = BubuColor.Danger, fontSize = 14.sp))
            ui.methods.firstOrNull { it.method == ui.method }?.let { MethodCard(it, ui.steps) }
            // 3. proof
            Text(stringResource(R.string.dp_receipt_title), style = BubuType.heading.copy(fontSize = 20.sp, color = BubuColor.Ink), modifier = Modifier.padding(top = 6.dp))
            Text(stringResource(R.string.dp_receipt_body), style = StageBodyMuted)
            ProofCard(ui.proofName, a.onCamera, a.onGallery, a.onRemoveProof, error = ui.showErrors && ui.proofName == null)
            BubuTextField(ui.reference, a.onReference, label = stringResource(R.string.dp_reference_opt), placeholder = stringResource(R.string.dp_reference_hint))
        }
    }
}

@Composable
private fun MethodCard(m: InstructionMethod, serverSteps: List<String>) {
    val clip = LocalClipboardManager.current
    val copied = stringResource(R.string.dp_copy)
    StageCard {
        Text(stringResource(R.string.dp_how_title), style = StageLabel.copy(fontWeight = FontWeight.Bold, fontSize = 18.sp))
        val acc = m.account
        if (acc != null) {
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Color.White).border(1.dp, BubuColor.Lavender, RoundedCornerShape(16.dp)).padding(start = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).padding(vertical = 10.dp)) {
                    Text(stringResource(if (m.method == "flexy") R.string.dp_flexy_number else R.string.dp_rip), style = StageBodyMuted.copy(fontSize = 14.sp, lineHeight = 20.sp))
                    Text("⁦" + acc + "⁩", style = StageLabel.copy(fontSize = 18.sp, fontFeatureSettings = "tnum"), maxLines = 2)
                    if (!m.holder.isNullOrBlank()) Text(m.holder, style = StageBodyMuted.copy(fontSize = 14.sp, lineHeight = 20.sp), maxLines = 2)
                }
                Box(Modifier.size(56.dp).pressScale({ m.toCopy?.let { clip.setText(AnnotatedString(it)) } }).semantics { contentDescription = copied }, contentAlignment = Alignment.Center) { BubuIcon("receipt_long", size = 22.dp, tint = BubuColor.Electric) }
            }
        }
        val steps = serverSteps.ifEmpty { listOf(stringResource(R.string.dp_step_1), stringResource(R.string.dp_step_2), stringResource(R.string.dp_step_3), stringResource(R.string.dp_step_4)) }
        steps.forEachIndexed { i, t ->
            Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(Modifier.size(28.dp).clip(CircleShape).background(BubuColor.StageDeep), contentAlignment = Alignment.Center) { Text("${i + 1}", style = BubuType.label.copy(color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)) }
                Text(t, style = StageBody, modifier = Modifier.weight(1f))
            }
        }
    }
}

@Composable
internal fun ProofCard(name: String?, onCamera: () -> Unit, onGallery: () -> Unit, onRemove: () -> Unit, error: Boolean = false) {
    val shape = RoundedCornerShape(22.dp)
    Column(
        Modifier.fillMaxWidth().clip(shape).background(if (name != null) BubuColor.SuccessSoft else BubuColor.Tint).border(BorderStroke(if (error) 2.dp else 1.dp, if (error) BubuColor.Danger else if (name != null) BubuColor.Success else BubuColor.Lilac), shape).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp), horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (name != null) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StageTick(true)
                Text(stringResource(R.string.dp_receipt_added), style = StageLabel.copy(color = BubuColor.OnSuccessSoft), modifier = Modifier.weight(1f), maxLines = 2)
            }
            StageButton(stringResource(R.string.dp_replace_photo), onRemove, kind = StageButtonKind.Glass)
        } else {
            BubuIcon("add_a_photo", size = 30.dp, tint = BubuColor.Electric)
            StageButton(stringResource(R.string.dp_take_photo), onCamera, leadingIcon = "photo_camera")
            StageButton(stringResource(R.string.dp_pick_gallery), onGallery, kind = StageButtonKind.Glass, leadingIcon = "upload_file")
        }
    }
}

// ---------------------------------------------------------------------------------------------------------------- top-up status / history
data class TopUpStatusUi(val topup: WalletTopup, val offline: Boolean = false)

/** After sending: the receipt is with the team; the balance changes only when staff approve it. */
@Composable
fun TopUpStatusContent(ui: TopUpStatusUi, onHistory: () -> Unit, onWallet: () -> Unit) {
    StagePage(
        title = stringResource(R.string.dp_sent_title), onBack = onWallet, eyebrow = stringResource(R.string.dp_wallet_eyebrow),
        footer = { StageButton(stringResource(R.string.dp_back_wallet), onWallet); StageTextLink(stringResource(R.string.dp_my_topups), onHistory) },
    ) {
        BubuEnterItem(0) { TopupCard(ui.topup) }
        BubuEnterItem(1) { Text(stringResource(R.string.dp_sent_body), style = StageBody) }
    }
}

@Composable
private fun statusLabel(s: String) = stringResource(when (s) {
    "approved" -> R.string.dp_st_approved; "rejected" -> R.string.dp_st_rejected; "needs_info" -> R.string.dp_st_needs_info; "pending" -> R.string.dp_st_pending; else -> R.string.dp_st_other
})

@Composable
private fun TopupCard(t: WalletTopup) {
    val ok = t.status == "approved"; val bad = t.status == "rejected"
    StageCard(tint = false) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f)) {
                Text(money(t.amountDzd), style = BubuType.heading.copy(color = BubuColor.Ink, fontSize = 22.sp, fontFeatureSettings = "tnum"), maxLines = 1)
                val sub = listOfNotNull(if (t.method.isNotBlank()) methodName(t.method) else null, shortDate(t.createdAt).ifEmpty { null }).joinToString(" · ")
                if (sub.isNotEmpty()) Text(sub, style = StageBodyMuted.copy(fontSize = 14.sp, lineHeight = 20.sp), maxLines = 2)
            }
            val bg = when { ok -> BubuColor.Lime; bad -> BubuColor.DangerSoft; else -> BubuColor.WarningSoft }
            val fg = when { ok -> BubuColor.Ink; bad -> BubuColor.OnDangerSoft; else -> BubuColor.OnWarningSoft }
            Box(Modifier.clip(RoundedCornerShape(999.dp)).background(bg).padding(horizontal = 12.dp, vertical = 6.dp)) { Text(statusLabel(t.status), style = BubuType.label.copy(color = fg, fontSize = 14.sp, fontWeight = FontWeight.Bold), maxLines = 2) }
        }
        if (bad && !t.rejectionReason.isNullOrBlank()) Text(t.rejectionReason, style = StageBody.copy(color = BubuColor.Danger), maxLines = 4)
        if (t.status == "pending") Text(stringResource(R.string.dp_st_pending_hint), style = StageBodyMuted)
    }
}

data class TopUpHistoryUi(val phase: LoadPhase = LoadPhase.CONTENT, val topups: List<WalletTopup> = emptyList(), val offline: Boolean = false)

@Composable
fun TopUpHistoryContent(ui: TopUpHistoryUi, onBack: () -> Unit, onTopUp: () -> Unit, onRetry: () -> Unit) {
    StagePage(stringResource(R.string.dp_my_topups), onBack, eyebrow = stringResource(R.string.dp_wallet_eyebrow), notice = { if (ui.offline) StageNotice(stringResource(R.string.dp_offline_strip), icon = "wifi_off") }) {
        PhaseBody(ui.phase, onRetry) {
            if (ui.topups.isEmpty()) EmptyState(stringResource(R.string.dp_topups_empty), body = stringResource(R.string.dp_topups_empty_body), actionText = stringResource(R.string.dp_top_up), onAction = onTopUp)
            else ui.topups.sortedByDescending { it.createdAt ?: "" }.forEachIndexed { i, t -> BubuEnterItem(i) { TopupCard(t) } }
        }
    }
}

/** The dashboard wallet card (replaces the weekly commission card): balance, rides left and the compact Recharger. */
@Composable
fun WalletDashCard(summary: WalletSummary?, onOpen: () -> Unit, onTopUp: () -> Unit, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(24.dp)
    val lang = bubuLang()
    Row(
        modifier.fillMaxWidth().heightIn(min = 76.dp).clip(shape).background(BubuColor.Lavender).pressScale(onOpen).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(stringResource(R.string.dp_wallet_card), style = StageLabel.copy(fontWeight = FontWeight.Bold), maxLines = 1)
            if (summary == null) Text(stringResource(R.string.gd_dash), style = BubuType.priceSm.copy(color = BubuColor.Electric, fontSize = 20.sp))
            else {
                Text(BubuFormat.exact(summary.balanceDzd, lang) + " " + BubuFormat.currency(lang), style = BubuType.priceSm.copy(color = BubuColor.Electric, fontSize = 20.sp, fontFeatureSettings = "tnum"), maxLines = 1)
                Text(pluralStringResource(R.plurals.dp_rides_left, summary.ridesLeft, summary.ridesLeft), style = StageBodyMuted.copy(fontSize = 14.sp, lineHeight = 20.sp), maxLines = 2)
            }
        }
        StageButton(stringResource(R.string.dp_top_up), onTopUp, fill = false, kind = StageButtonKind.Lime)
    }
}
