package dz.kherja.app.ui.screens.driver.glass

import androidx.compose.ui.text.font.FontWeight
import androidx.compose.runtime.getValue
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.ui.graphics.Brush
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dz.kherja.app.R
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.unit.sp
import dz.kherja.app.data.model.DriverApprovalStatus
import dz.kherja.app.ui.glass.*
import dz.kherja.app.ui.glass.motion.BubuEnterItem
import androidx.compose.foundation.layout.ColumnScope

// ============================================================================ D02 — welcome / role
enum class DriverRoleUi { RIDE_DELIVERY, COURIER }

@Composable
fun DriverWelcomeContent(role: DriverRoleUi, onRole: (DriverRoleUi) -> Unit, onContinue: () -> Unit, onBack: (() -> Unit)?) {
    NBDriverCurvedPage(
        title = stringResource(R.string.gd_welcome_title), subtitle = stringResource(R.string.gd_welcome_body), onBack = onBack, backDescription = stringResource(R.string.gd_back), footerIndex = 3,
        footer = { NBButton(stringResource(R.string.gd_continue), onContinue, trailingIcon = "arrow_forward") }
    ) {
        BubuEnterItem(1) { RoleCard(stringResource(R.string.gd_role_ride), stringResource(R.string.gd_role_ride_sub), "directions_car", role == DriverRoleUi.RIDE_DELIVERY) { onRole(DriverRoleUi.RIDE_DELIVERY) } }
        BubuEnterItem(2) { RoleCard(stringResource(R.string.gd_role_courier), stringResource(R.string.gd_role_courier_sub), "two_wheeler", role == DriverRoleUi.COURIER) { onRole(DriverRoleUi.COURIER) } }
    }
}

@Composable
private fun RoleCard(title: String, sub: String, icon: String, selected: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(26.dp)
    Row(
        Modifier.fillMaxWidth().bubuShadow(y = 4.dp, blur = 16.dp, shape = shape, color = BubuColor.Navy, alpha = 0.06f).clip(shape).background(Color.White)
            .border(2.dp, if (selected) BubuColor.Blue else Color.Transparent, shape).pressScale(onClick).heightIn(min = 80.dp).padding(16.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Box(Modifier.size(46.dp).clip(RoundedCornerShape(15.dp)).background(if (selected) BubuColor.Blue else NBPalette.TileBg), contentAlignment = Alignment.Center) { BubuIcon(icon, size = 24.dp, tint = if (selected) Color.White else BubuColor.Blue) }
        Column(Modifier.weight(1f)) { Text(title, style = BubuType.bodyLg.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)); Text(sub, style = BubuType.body.copy(color = BubuColor.TextSecondary, fontSize = 13.sp)) }
        if (selected) BubuIcon("check_circle", size = 24.dp, tint = BubuColor.Blue, filled = true) else BubuRadio(false)
    }
}

// ============================================================================ D03 / D10 / D11 — registration & vehicle information (car and motorcycle)
data class DriverVehicleFormUi(
    val moto: Boolean = false, val licence: String = "", val make: String = "", val model: String = "", val year: String = "", val color: String = "", val plate: String = "",
    val showErrors: Boolean = false, val submitting: Boolean = false, val errorText: String? = null, val offline: Boolean = false,
    val edit: Boolean = false, val stepText: String? = null, val lockType: Boolean = false,
)

data class DriverVehicleFormActions(
    val onMoto: (Boolean) -> Unit = {}, val onLicence: (String) -> Unit = {}, val onMake: (String) -> Unit = {}, val onModel: (String) -> Unit = {}, val onYear: (String) -> Unit = {},
    val onColor: (String) -> Unit = {}, val onPlate: (String) -> Unit = {}, val onSubmit: () -> Unit = {}, val onBack: () -> Unit = {},
)

@Composable
fun DriverVehicleFormContent(s: DriverVehicleFormUi, a: DriverVehicleFormActions) {
    val req = stringResource(R.string.gd_required)
    val title = stringResource(if (s.edit) R.string.gd_update_vehicle else if (s.moto) R.string.gd_moto_info else R.string.gd_vehicle_info)
    val footer: @Composable ColumnScope.() -> Unit = { NBButton(stringResource(if (s.edit) R.string.gd_save else R.string.gd_save_continue), a.onSubmit, trailingIcon = if (s.edit) null else "arrow_forward", loading = s.submitting, enabled = !s.offline) }
    val body: @Composable ColumnScope.() -> Unit = {
        if (!s.lockType) BubuEnterItem(1) { Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            BubuChoiceChip(stringResource(R.string.gd_vehicle_car), !s.moto, { a.onMoto(false) }, icon = "directions_car")
            BubuChoiceChip(stringResource(R.string.gd_vehicle_moto), s.moto, { a.onMoto(true) }, icon = "two_wheeler")
        } }
        BubuEnterItem(2) {
        WhiteCard {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (!s.edit) BubuTextField(s.licence, a.onLicence, label = stringResource(if (s.moto) R.string.gd_licence_moto else R.string.gd_licence), error = if (s.showErrors && s.licence.isBlank()) req else null)
                BubuTextField(s.make, a.onMake, label = stringResource(if (s.moto) R.string.gd_moto_make else R.string.gd_make), error = if (s.showErrors && s.make.isBlank()) req else null)
                BubuTextField(s.model, a.onModel, label = stringResource(if (s.moto) R.string.gd_moto_model else R.string.gd_model), error = if (s.showErrors && s.model.isBlank()) req else null)
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    BubuTextField(s.year, a.onYear, Modifier.weight(1f), label = stringResource(R.string.gd_year), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), error = if (s.showErrors && s.year.isNotBlank() && s.year.toIntOrNull() == null) req else null)
                    BubuTextField(s.color, a.onColor, Modifier.weight(1f), label = stringResource(R.string.gd_color))
                }
                BubuTextField(s.plate, a.onPlate, label = stringResource(R.string.gd_plate), error = if (s.showErrors && s.plate.isBlank()) req else null)
                if (s.errorText != null) BubuInlineError(s.errorText)
            }
        }
        }
    }
    if (s.edit) NBDriverPage(title, a.onBack, trailing = { s.stepText?.let { DriverChip(it) } }, notice = { DriverOfflineStrip(s.offline) }, footer = footer, backDescription = stringResource(R.string.gd_back), content = body)
    else NBDriverCurvedPage(title, a.onBack, trailing = { s.stepText?.let { DriverChip(it) } }, notice = { DriverOfflineStrip(s.offline) }, footer = footer, backDescription = stringResource(R.string.gd_back), footerIndex = 3, content = body)
}

// ============================================================================ D06–D09 / D12 / D13 — one document upload (Stitch d07/d08/d09)
enum class DocSlot { EMPTY, UPLOADING, UPLOADED, APPROVED, REJECTED, ERROR }

data class DriverDocUploadUi(
    val titleRes: Int = R.string.gd_doc_licence, val bodyRes: Int = R.string.gd_doc_licence_body, val hintRes: Int = R.string.gd_doc_hint,
    val slot: DocSlot = DocSlot.EMPTY, val reason: String? = null, val stepText: String? = null, val offline: Boolean = false, val errorText: String? = null,
)

data class DriverDocUploadActions(val onCamera: () -> Unit = {}, val onGallery: () -> Unit = {}, val onContinue: () -> Unit = {}, val onBack: () -> Unit = {})

@Composable
fun DriverDocUploadContent(s: DriverDocUploadUi, a: DriverDocUploadActions) {
    NBDriverPage(
        title = stringResource(s.titleRes), onBack = a.onBack, backDescription = stringResource(R.string.gd_back), trailing = { s.stepText?.let { DriverChip(it) } }, notice = { DriverOfflineStrip(s.offline) },
        header = { Text(stringResource(s.bodyRes), style = BubuType.bodyLg.copy(color = NBPalette.Muted)) },
        footer = { NBButton(stringResource(R.string.gd_save_continue), a.onContinue, trailingIcon = "arrow_forward", enabled = s.slot == DocSlot.UPLOADED || s.slot == DocSlot.APPROVED) }
    ) {
        val done = s.slot == DocSlot.UPLOADED || s.slot == DocSlot.APPROVED
        val shape = RoundedCornerShape(28.dp)
        val stroke = when { s.slot == DocSlot.REJECTED || s.slot == DocSlot.ERROR -> BubuColor.Danger; done -> BubuColor.Success; else -> BubuColor.Blue.copy(alpha = 0.4f) }
        BubuEnterItem(1) { Column(
            Modifier.fillMaxWidth().height(190.dp).clip(shape).background(Color.White).dashedBorder(stroke, shape),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center
        ) {
            Box(Modifier.size(48.dp).clip(CircleShape).background(if (done) BubuColor.SuccessSoft else BubuColor.LightBlue), contentAlignment = Alignment.Center) {
                if (s.slot == DocSlot.UPLOADING) BubuSpinner() else BubuIcon(if (done) "check_circle" else "add_a_photo", size = 24.dp, tint = if (done) BubuColor.Success else BubuColor.Navy)
            }
            Text(
                stringResource(when (s.slot) { DocSlot.UPLOADING -> R.string.gd_doc_uploading; DocSlot.UPLOADED -> R.string.gd_doc_uploaded; DocSlot.APPROVED -> R.string.gd_doc_approved; DocSlot.REJECTED -> R.string.gd_doc_rejected; DocSlot.ERROR -> R.string.gd_doc_error; else -> R.string.gd_doc_upload }),
                style = BubuType.section.copy(fontSize = androidx.compose.ui.unit.TextUnit(17f, androidx.compose.ui.unit.TextUnitType.Sp)), modifier = Modifier.padding(top = 12.dp)
            )
            Text(stringResource(s.hintRes), style = BubuType.body.copy(color = BubuColor.TextSecondary), textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
        } }
        if (!s.reason.isNullOrBlank() && s.slot == DocSlot.REJECTED) BubuInlineError(s.reason)
        if (s.errorText != null) BubuInlineError(s.errorText)
        BubuEnterItem(2) { Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            NBButton(stringResource(R.string.gd_take_photo), a.onCamera, Modifier.weight(1f), style = BubuButtonStyle.Glass, leadingIcon = "photo_camera", compact = true, enabled = s.slot != DocSlot.UPLOADING && !s.offline)
            NBButton(stringResource(R.string.gd_choose_file), a.onGallery, Modifier.weight(1f), style = BubuButtonStyle.Glass, leadingIcon = "upload_file", compact = true, enabled = s.slot != DocSlot.UPLOADING && !s.offline)
        } }
    }
}

private fun Modifier.dashedBorder(color: Color, @Suppress("UNUSED_PARAMETER") shape: RoundedCornerShape): Modifier = this.drawWithContent {
    drawContent()
    val r = 28.dp.toPx()
    drawRoundRect(
        color, cornerRadius = androidx.compose.ui.geometry.CornerRadius(r, r),
        style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2.dp.toPx(), pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(18f, 12f)))
    )
}

// ============================================================================ D14 / D15 / D16 / D17 — documents review + verification states
data class DocRowUi(val key: String, val titleRes: Int, val status: String?, val reason: String? = null, val required: Boolean = true)

data class DriverVerificationUi(
    val approval: DriverApprovalStatus = DriverApprovalStatus.PENDING_DOCUMENTS, val rows: List<DocRowUi> = emptyList(), val rejectionReason: String? = null,
    val allRequiredUploaded: Boolean = false, val submitted: Boolean = false, val loading: Boolean = false, val error: String? = null, val offline: Boolean = false, val busy: Boolean = false,
)

data class DriverVerificationActions(
    val onOpenDoc: (String) -> Unit = {}, val onSubmit: () -> Unit = {}, val onRefresh: () -> Unit = {}, val onSupport: () -> Unit = {}, val onHome: () -> Unit = {}, val onBack: () -> Unit = {},
)

@Composable
fun DriverVerificationContent(s: DriverVerificationUi, a: DriverVerificationActions) {
    val approved = s.approval == DriverApprovalStatus.APPROVED
    val rejected = s.approval == DriverApprovalStatus.REJECTED || s.approval == DriverApprovalStatus.SUSPENDED
    val reviewing = s.approval == DriverApprovalStatus.UNDER_REVIEW || (s.approval == DriverApprovalStatus.PENDING_DOCUMENTS && s.submitted)
    NBDriverPage(
        title = "", onBack = a.onBack, backDescription = stringResource(R.string.gd_back), notice = { DriverOfflineStrip(s.offline) },
        header = { BubuEnterItem(0) { NBStatusHeader(
            when { approved -> "verified"; rejected -> "error"; reviewing -> "hourglass_top"; else -> "description" },
            stringResource(when { approved -> R.string.gd_ver_approved; rejected -> R.string.gd_ver_rejected; reviewing -> R.string.gd_ver_review; else -> R.string.gd_ver_docs }),
            body = if (rejected && !s.rejectionReason.isNullOrBlank()) s.rejectionReason else stringResource(when { approved -> R.string.gd_ver_approved_body; rejected -> R.string.gd_ver_rejected_body; reviewing -> R.string.gd_ver_review_body; else -> R.string.gd_ver_docs_body }),
            tone = when { approved -> BubuTone.Success; rejected -> BubuTone.Danger; reviewing -> BubuTone.Warning; else -> BubuTone.Info }
        ) } },
        footer = {
            when {
                approved -> NBButton(stringResource(R.string.gd_start_driving), a.onHome)
                reviewing -> { NBButton(stringResource(R.string.gd_refresh_status), a.onRefresh, loading = s.busy); NBButton(stringResource(R.string.gd_contact_support), a.onSupport, style = BubuButtonStyle.Glass, compact = true) }
                else -> { NBButton(stringResource(R.string.gd_submit_review), a.onSubmit, enabled = s.allRequiredUploaded && !s.offline, loading = s.busy); NBButton(stringResource(R.string.gd_contact_support), a.onSupport, style = BubuButtonStyle.Glass, compact = true) }
            }
        }
    ) {
        // Skeleton -> rows: the container stays composed, so the rows de-blur in when the list arrives.
        Column(Modifier.bubuDeblur(s.loading && s.rows.isEmpty())) {
        if (s.loading && s.rows.isEmpty()) SkeletonCard(lines = 3)
        else if (s.error != null && s.rows.isEmpty()) ErrorState(s.error, retryText = stringResource(R.string.gd_retry), onRetry = a.onRefresh)
        else Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            // board "Documents": progress card (lime count + violet bar), then one white card per document
            val done = s.rows.count { it.status == "approved" }
            BubuEnterItem(1) {
                WhiteCard {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(R.string.vb_docs_file), style = BubuType.label.copy(fontWeight = FontWeight.Bold), modifier = Modifier.weight(1f))
                        dz.kherja.app.ui.glass.LimeBadge(stringResource(R.string.vb_docs_progress, done, s.rows.size))
                    }
                    val f by androidx.compose.animation.core.animateFloatAsState(if (s.rows.isEmpty()) 0f else done.toFloat() / s.rows.size, dz.kherja.app.ui.glass.motion.bubuMotion().counter(), label = "docs")
                    Box(Modifier.padding(top = 10.dp).fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)).background(BubuColor.OutlineVariant)) {
                        Box(Modifier.fillMaxWidth(f).fillMaxHeight().clip(RoundedCornerShape(4.dp)).background(Brush.horizontalGradient(listOf(Color(0xFF2B3137), BubuColor.Navy))))
                    }
                }
            }
            s.rows.forEachIndexed { i, r ->
                val ok = r.status == "approved"
                val shape = RoundedCornerShape(22.dp)
                BubuEnterItem(2 + i) {
                Row(
                    Modifier.fillMaxWidth().bubuShadow(y = 8.dp, blur = 22.dp, shape = shape, color = BubuColor.ShadowNavy, alpha = 0.08f).clip(shape).background(Color.White)
                        .let { if (!approved && !reviewing) it.pressScale({ a.onOpenDoc(r.key) }) else it }.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    BubuOrb("description", 40.dp, active = ok)
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(r.titleRes), style = BubuType.label.copy(fontSize = 14.sp, fontWeight = FontWeight.Bold))
                        if (!r.reason.isNullOrBlank() && r.status == "rejected") Text(r.reason, style = BubuType.bodySm.copy(color = BubuColor.Danger), maxLines = 2)
                    }
                    when {
                        ok -> dz.kherja.app.ui.glass.LimeBadge(stringResource(R.string.gd_doc_st_approved))
                        r.status == null && !approved && !reviewing -> Text(stringResource(R.string.vb_send), style = BubuType.label.copy(color = BubuColor.Navy, fontSize = 13.sp, fontWeight = FontWeight.Bold))
                        else -> StatusBadge(
                            stringResource(when (r.status) { "rejected" -> R.string.gd_doc_st_rejected; "pending" -> R.string.gd_doc_st_review; else -> R.string.gd_doc_st_missing }),
                            when (r.status) { "rejected" -> BubuStatus.Danger; "pending" -> BubuStatus.Warning; else -> BubuStatus.Neutral }
                        )
                    }
                }
                }
            }
        }
        }
    }
}
