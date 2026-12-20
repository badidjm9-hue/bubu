package dz.kherja.app.glass

import androidx.compose.runtime.Composable
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import dz.kherja.app.data.model.*
import dz.kherja.app.data.repository.ProofResult
import dz.kherja.app.ui.glass.BubuTheme
import dz.kherja.app.ui.screens.driver.glass.*
import org.junit.Rule
import org.junit.Test

/** Manual commission payments V2 (Flexy / BaridiMob + proof), EN / FR / AR (RTL), fontScale 1.3 on the key screens. Sample copy below is test data, not app data. */
private object CommissionShots {
    private const val NOW = "2026-12-07T15:00:00+01:00"
    private val now = java.time.OffsetDateTime.parse(NOW).toInstant().toEpochMilli()
    private const val CODE = "BUBU-3F9A2C71-2026W49"

    private fun pay(status: String, q: String? = null, code: String? = null, reason: String? = null, thread: List<PaymentThreadEvent> = emptyList(), created: String = "2026-12-07T10:00:00+01:00") =
        CommissionPayment("p1", "w1", "flexy", 300.0, "FX 889977", status = status, rejectionReason = reason, createdAtLocal = created, createdAt = created, reviewedAtLocal = "2026-12-08T09:30:00+01:00",
            settlementReferenceCode = CODE, rejectionCode = code, infoQuestion = q, infoRequestedAtLocal = "2026-12-07T12:00:00+01:00", infoExpiresAtLocal = "2026-12-12T12:00:00+01:00", canRespond = status == "needs_info", thread = thread)

    fun render(lang: String, large: Boolean, snap: (String, @Composable () -> Unit) -> Unit) {
        val (question, answer, reasonText, holder) = when (lang) {
            "ar" -> listOf("الوصل مقطوع، أرسل لقطة الشاشة كاملة من فضلك", "أرسلت لقطة الشاشة الكاملة", "الصورة غير واضحة", "بوبو ش.ذ.م.م")
            "fr" -> listOf("Le reçu est coupé, envoyez la capture complète s’il vous plaît", "J’ai envoyé la capture complète", "La photo est floue", "BUBU SARL")
            else -> listOf("The receipt is cropped, please send the full screenshot", "I sent the full screenshot", "The photo is blurry", "BUBU SARL")
        }
        val methods = listOf(
            InstrMethodUi("flexy", holder, "0550123456", "0550123456", "Flexy 0550123456 - $holder - 500 DZD - note: $CODE"),
            InstrMethodUi("baridimob", holder, "00799999000123456789", "00799999000123456789", "BaridiMob RIP 00799999000123456789 - $holder - 500 DZD - note: $CODE"),
        )
        val ins = PayInstructionsUi(methods, "flexy", CODE, 500.0, "2026-12-09")
        snap("instructions_flexy") { CommissionInstructionsContent(ins, PayInstructionsActions()) }
        if (!large) {
            snap("instructions_baridimob") { CommissionInstructionsContent(ins.copy(selected = "baridimob"), PayInstructionsActions()) }
            snap("instructions_loading") { CommissionInstructionsContent(PayInstructionsUi(loading = true), PayInstructionsActions()) }
            snap("form_empty") { CommissionFormContent(PayFormUi("flexy", 500.0), PayFormActions()) }
            snap("form_partial") { CommissionFormContent(PayFormUi("flexy", 500.0, "200", "FX 889977", "proof.jpg"), PayFormActions()) }
            snap("form_full") { CommissionFormContent(PayFormUi("baridimob", 500.0, "500", "BM-9104", "proof.jpg"), PayFormActions()) }
            snap("form_errors") { CommissionFormContent(PayFormUi("flexy", 500.0, "900", "12", null, showErrors = true, proofProblem = ProofResult.TooLarge), PayFormActions()) }
            snap("form_uploading") { CommissionFormContent(PayFormUi("flexy", 500.0, "300", "FX 889977", "proof.jpg", submitting = true), PayFormActions()) }
            snap("form_offline") { CommissionFormContent(PayFormUi("flexy", 500.0, "300", "FX 889977", "proof.jpg", offline = true), PayFormActions()) }
            snap("form_dup_ref") { CommissionFormContent(PayFormUi("flexy", 500.0, "300", "FX 889977", "proof.jpg", error = PayError.DuplicateReference), PayFormActions()) }
            snap("form_dup_proof") { CommissionFormContent(PayFormUi("flexy", 500.0, "300", "FX 889977", "proof.jpg", error = PayError.DuplicateProof), PayFormActions()) }
            snap("form_rate_limited") { CommissionFormContent(PayFormUi("flexy", 500.0, "300", "FX 889977", "proof.jpg", error = PayError.RateLimited(1800)), PayFormActions()) }
            snap("form_network_retry") { CommissionFormContent(PayFormUi("flexy", 500.0, "300", "FX 889977", "proof.jpg", error = PayError.Network), PayFormActions()) }
            snap("detail_pending") { PaymentDetailContent(PaymentDetailUi(pay("pending"), nowMs = now), PaymentDetailActions()) }
            snap("detail_pending_over_sla") { PaymentDetailContent(PaymentDetailUi(pay("pending", created = "2026-12-05T10:00:00+01:00"), nowMs = now), PaymentDetailActions()) }
            snap("detail_approved") { PaymentDetailContent(PaymentDetailUi(pay("approved", thread = listOf(PaymentThreadEvent("1", "submitted", "driver", null, "2026-12-07T10:00:00+01:00"), PaymentThreadEvent("2", "approved", "staff", null, "2026-12-08T09:30:00+01:00"))), nowMs = now), PaymentDetailActions()) }
            snap("detail_rejected") { PaymentDetailContent(PaymentDetailUi(pay("rejected", code = "proof_unreadable", reason = reasonText), nowMs = now), PaymentDetailActions()) }
            snap("detail_unknown_status") { PaymentDetailContent(PaymentDetailUi(pay("awaiting_bank"), nowMs = now), PaymentDetailActions()) }
            snap("receipt_payment") { ReceiptContent(ReceiptUi("BUBU-R-1A2B3C4D", "2026-11-30 – 2026-12-07", listOf(ReceiptRowUi("flexy", 300.0, "FX 889977", "2026-12-08T09:30:00+01:00")), 1200.0, 700.0, 500.0), ReceiptActions()) }
            snap("receipt_settlement_full") { ReceiptContent(ReceiptUi("BUBU-S-1A2B3C4D", "2026-11-30 – 2026-12-07", listOf(ReceiptRowUi("flexy", 700.0, "FX 889977", "2026-12-08T09:30:00+01:00"), ReceiptRowUi("baridimob", 500.0, "BM-9104", "2026-12-09T09:30:00+01:00")), 1200.0, 1200.0, 0.0, true), ReceiptActions()) }
            val commission = CommissionUi(CommissionState.NEEDS_INFO, 15, 800.0, 2400.0, 1600.0, 300.0, 0.0, "2026-12-10", null, listOf(
                PaymentRowUi("p1", "flexy", 300.0, "needs_info", "2026-12-07", "FX 889977", null), PaymentRowUi("p2", "baridimob", 400.0, "approved", "2026-12-01", "BM-9104", null),
                PaymentRowUi("p3", "flexy", 200.0, "rejected", "2026-11-28", "FX 11", reasonText)), payableDzd = 500.0, needsInfoCount = 1, needsInfoPaymentId = "p1")
            snap("dashboard_needs_info") { CommissionDashboardContent(commission, CommissionActions()) }
            snap("dashboard_partial_pending") { CommissionDashboardContent(commission.copy(state = CommissionState.DUE, needsInfoCount = 0, recent = commission.recent.map { it.copy(status = if (it.status == "needs_info") "pending" else it.status) }), CommissionActions()) }
            snap("history_weeks") {
                SettlementHistoryContent(SettlementHistoryUi(settlements = listOf(
                    SettlementRowUi("w1", "11/30 – 12/07", 1200.0, 500.0, "partially_paid", 400.0, CODE, 200.0, commission.recent.take(2), true),
                    SettlementRowUi("w0", "11/23 – 11/30", 900.0, 0.0, "paid", 900.0, "BUBU-3F9A2C71-2026W48", 0.0, listOf(PaymentRowUi("p9", "baridimob", 900.0, "approved", "2026-11-29", "BM-1", null)), true)), tab = 1), {}, {}, {})
            }
            snap("overdue_blocked") { CommissionOverdueContent(OverdueUi(2100.0, "2026-11-27", payableDzd = 2100.0), {}, {}, {}) }
            snap("overdue_needs_info") { CommissionOverdueContent(OverdueUi(2100.0, "2026-11-27", payableDzd = 1800.0, underReviewDzd = 300.0, needsInfo = true), {}, {}, {}) }
            snap("overdue_waiting_review") { CommissionOverdueContent(OverdueUi(2100.0, "2026-11-27", payableDzd = 0.0, underReviewDzd = 2100.0), {}, {}, {}) }
            val title = { r: Int -> when (lang) { "ar" -> arrayOf("تم استلام الدفعة", "تمت الموافقة على الدفعة", "يمكنك العمل مجدداً", "تم رفض الدفعة", "تحتاج BUBU إلى معلومات إضافية", "العمولة مستحقة قريباً", "العمولة مستحقة اليوم", "العمولة متأخرة")[r]
                "fr" -> arrayOf("Paiement reçu", "Paiement approuvé", "Vous pouvez de nouveau vous connecter", "Paiement refusé", "BUBU a besoin d’informations", "Commission bientôt due", "Commission due aujourd’hui", "Commission en retard")[r]
                else -> arrayOf("Payment received", "Payment approved", "You can go online again", "Payment rejected", "BUBU needs more information", "Commission due soon", "Commission due today", "Commission overdue")[r] } }
            val types = listOf(NotificationType.COMMISSION_PAYMENT_SUBMITTED, NotificationType.COMMISSION_PAYMENT_APPROVED, NotificationType.COMMISSION_UNBLOCKED, NotificationType.COMMISSION_PAYMENT_REJECTED,
                NotificationType.COMMISSION_PAYMENT_NEEDS_INFO, NotificationType.COMMISSION_REMINDER_DUE_SOON, NotificationType.COMMISSION_REMINDER_DUE_TODAY, NotificationType.COMMISSION_OVERDUE)
            snap("notifications") { DriverNotificationsContent(DriverNotifState(types.mapIndexed { i, t -> DriverNotifItem("n$i", title(i), if (i == 4) question else "300 DZD", i % 2 == 0, t) }), DriverNotifActions()) }
            snap("home_needs_info") { DriverDashboardContent(DriverSamples.dash.copy(commissionActionRequired = true), DriverDashboardActions()) }
        } else {
            snap("detail_needs_info") { PaymentDetailContent(PaymentDetailUi(pay("needs_info", q = question), nowMs = now, reply = ReplyUi(answer, "proof.jpg")), PaymentDetailActions()) }
            snap("form_errors") { CommissionFormContent(PayFormUi("flexy", 500.0, "900", "12", null, showErrors = true), PayFormActions()) }
            snap("overdue_blocked") { CommissionOverdueContent(OverdueUi(2100.0, "2026-11-27", payableDzd = 2100.0), {}, {}, {}) }
        }
        if (!large) snap("detail_needs_info") { PaymentDetailContent(PaymentDetailUi(pay("needs_info", q = question), nowMs = now, reply = ReplyUi(answer, "proof.jpg")), PaymentDetailActions()) }
        if (!large) snap("detail_needs_info_empty_reply") { PaymentDetailContent(PaymentDetailUi(pay("needs_info", q = question), nowMs = now), PaymentDetailActions()) }
    }
}

private const val CP_THEME = "android:Theme.Material.Light.NoActionBar"
private fun Paparazzi.cpSnap(name: String, content: @Composable () -> Unit) = snapshot(name) { androidx.compose.runtime.CompositionLocalProvider(dz.kherja.app.ui.screens.passenger.glass.LocalEnterFrame provides 2_000L) { BubuTheme { dz.kherja.app.ui.glass.motion.ProvideBubuMotion(true) { content() } } } }
private val RTL = com.android.resources.LayoutDirection.RTL

class CommissionEnScreenshotTest {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_5, theme = CP_THEME)
    @Test fun en() = CommissionShots.render("en", false) { n, c -> paparazzi.cpSnap("en_$n", c) }
}
class CommissionEnLargeScreenshotTest {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_5.copy(fontScale = 1.3f), theme = CP_THEME)
    @Test fun en_fs13() = CommissionShots.render("en", true) { n, c -> paparazzi.cpSnap("en_fs13_$n", c) }
}
class CommissionFrScreenshotTest {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_5.copy(locale = "fr"), theme = CP_THEME)
    @Test fun fr() = CommissionShots.render("fr", false) { n, c -> paparazzi.cpSnap("fr_$n", c) }
}
class CommissionFrLargeScreenshotTest {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_5.copy(locale = "fr", fontScale = 1.3f), theme = CP_THEME)
    @Test fun fr_fs13() = CommissionShots.render("fr", true) { n, c -> paparazzi.cpSnap("fr_fs13_$n", c) }
}
class CommissionArScreenshotTest {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_5.copy(locale = "ar", layoutDirection = RTL), theme = CP_THEME, supportsRtl = true)
    @Test fun ar() = CommissionShots.render("ar", false) { n, c -> paparazzi.cpSnap("ar_$n", c) }
}
class CommissionArLargeScreenshotTest {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_5.copy(locale = "ar", layoutDirection = RTL, fontScale = 1.3f), theme = CP_THEME, supportsRtl = true)
    @Test fun ar_fs13() = CommissionShots.render("ar", true) { n, c -> paparazzi.cpSnap("ar_fs13_$n", c) }
}
