package dz.kherja.app.ui.screens.driver.stage

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dz.kherja.app.R
import dz.kherja.app.ui.glass.*
import dz.kherja.app.ui.glass.motion.BubuEnterItem

// =====================================================================================================================
// Vehicle registration wizard (DRIVER_PAGES_V3.md section 1): nine pages on the purple stage. Pure presentation: every value comes in
// through [WizardUi]; the wiring (camera, gallery, register, upload) is in VehicleWizardRoute.
// =====================================================================================================================

enum class PhotoState { EMPTY, UPLOADING, DONE, ERROR }

class PhotoUi(val state: PhotoState = PhotoState.EMPTY, val preview: ImageBitmap? = null)

enum class ReviewStatus { OK, MISSING, FIX, WAITING, OPTIONAL }

/** One line of "Vérifier les informations". [page] is the wizard page that fixes it (null = the documents hub). */
class ReviewRow(val key: String, val titleRes: Int, val status: ReviewStatus, val detail: String? = null, val page: WizardPage? = null, val required: Boolean = true)

enum class WizardSheet { CAPACITY, CERT, BRAND, COLOUR, HELP }

class VerifyUi(val notificationsOn: Boolean = false, val approved: Boolean = false, val rejectionReason: String? = null, val optionalDocsMissing: Boolean = true)

data class WizardUi(
    val page: WizardPage = WizardPage.VEHICLE,
    val moto: Boolean? = null, val capacity: EngineCapacity? = null, val cert: CertType? = null,
    val brand: String = "", val model: String = "", val colourId: String? = null, val year: String = "", val plate: String = "",
    val showErrors: Boolean = false, val submitting: Boolean = false, val errorText: String? = null, val offline: Boolean = false,
    val vehiclePhoto: PhotoUi = PhotoUi(), val certPhoto: PhotoUi = PhotoUi(), val criminal: PhotoUi = PhotoUi(),
    val review: List<ReviewRow> = emptyList(), val sendEnabled: Boolean = false, val sending: Boolean = false,
    val sheet: WizardSheet? = null, val brandQuery: String = "", val currentYear: Int = 2026, val verify: VerifyUi = VerifyUi(),
)

data class WizardActions(
    val onBack: () -> Unit = {}, val onClose: () -> Unit = {}, val onHelp: () -> Unit = {}, val onContinue: () -> Unit = {},
    val onMoto: (Boolean) -> Unit = {}, val onCapacity: (EngineCapacity) -> Unit = {}, val onCert: (CertType) -> Unit = {},
    val onBrand: (String) -> Unit = {}, val onModel: (String) -> Unit = {}, val onColour: (String) -> Unit = {}, val onYear: (String) -> Unit = {}, val onPlate: (String) -> Unit = {},
    val onSheet: (WizardSheet?) -> Unit = {}, val onBrandQuery: (String) -> Unit = {},
    val onCamera: () -> Unit = {}, val onGallery: () -> Unit = {}, val onSkip: () -> Unit = {},
    val onFix: (ReviewRow) -> Unit = {}, val onSend: () -> Unit = {}, val onNotifications: () -> Unit = {}, val onOptionalDocs: () -> Unit = {}, val onDone: () -> Unit = {}, val onSupport: () -> Unit = {},
)

@Composable
fun WizardContent(ui: WizardUi, a: WizardActions) {
    Box(Modifier.fillMaxSize()) {
        when (ui.page) {
            WizardPage.VEHICLE -> VehiclePage(ui, a)
            WizardPage.CAPACITY -> CapacityPage(ui, a)
            WizardPage.CERT -> CertPage(ui, a)
            WizardPage.INFO -> InfoPage(ui, a)
            WizardPage.VEHICLE_PHOTO -> PhotoPage(ui, a, R.string.dp_vphoto_title, R.string.dp_vphoto_body, ui.vehiclePhoto, example = true)
            WizardPage.CERT_PHOTO -> PhotoPage(ui, a, R.string.dp_cphoto_title, R.string.dp_cphoto_body, ui.certPhoto)
            WizardPage.CRIMINAL -> PhotoPage(ui, a, R.string.dp_crim_title, R.string.dp_crim_body, ui.criminal, optional = true)
            WizardPage.REVIEW -> ReviewPage(ui, a)
            WizardPage.STATUS -> StatusPage(ui, a)
        }
        WizardSheets(ui, a)
    }
}

@Composable
private fun Page(ui: WizardUi, a: WizardActions, title: String, canBack: Boolean = true, footer: @Composable ColumnScope.() -> Unit, content: @Composable ColumnScope.() -> Unit) {
    val step = VehicleWizardData.stepOf(ui.page)
    StagePage(
        title = title, onBack = if (canBack) a.onBack else null, step = step, onClose = a.onClose, onHelp = a.onHelp,
        notice = { if (ui.offline) StageNotice(stringResource(R.string.dp_offline_strip), icon = "wifi_off") }, footer = footer, content = content,
    )
}

// ---------------------------------------------------------------------------------------------------------------- 1. vehicle
@Composable
private fun VehiclePage(ui: WizardUi, a: WizardActions) = Page(ui, a, stringResource(R.string.dp_w1_title), canBack = false, footer = {
    StageButton(stringResource(R.string.dp_continue), a.onContinue, enabled = ui.moto != null, trailingIcon = "arrow_forward")
}) {
    BubuEnterItem(0) { StageChoiceRow(stringResource(R.string.dp_car), ui.moto == false, { a.onMoto(false) }, sub = stringResource(R.string.dp_car_sub), leading = { VehicleArt(false) }) }
    BubuEnterItem(1) { StageChoiceRow(stringResource(R.string.dp_moto), ui.moto == true, { a.onMoto(true) }, sub = stringResource(R.string.dp_moto_sub), leading = { VehicleArt(true) }) }
}

@Composable
private fun VehicleArt(moto: Boolean) {
    Canvas(Modifier.size(56.dp)) {
        translate(size.width / 2f, size.height / 2f + 4.dp.toPx()) { if (moto) drawBubuScooter(size.width * 1.0f) else drawBubuCar(size.width * 1.0f) }
    }
}

// ---------------------------------------------------------------------------------------------------------------- 2. capacity
@Composable
private fun capacityName(c: EngineCapacity) = stringResource(if (c == EngineCapacity.UNDER_125) R.string.dp_cap_under else R.string.dp_cap_over)

@Composable
private fun CapacityPage(ui: WizardUi, a: WizardActions) = Page(ui, a, stringResource(R.string.dp_w2_title), footer = {
    StageButton(stringResource(R.string.dp_continue), a.onContinue, enabled = ui.capacity != null, trailingIcon = "arrow_forward")
}) {
    Text(stringResource(R.string.dp_w2_body), style = StageBodyMuted)
    StageSelectField(stringResource(R.string.dp_cap_label), ui.capacity?.let { capacityName(it) }, stringResource(R.string.dp_choose), { a.onSheet(WizardSheet.CAPACITY) })
}

// ---------------------------------------------------------------------------------------------------------------- 3. certificate type
@Composable
private fun certName(c: CertType) = stringResource(if (c == CertType.PERMANENT) R.string.dp_cert_perm else R.string.dp_cert_temp)

@Composable
private fun CertPage(ui: WizardUi, a: WizardActions) = Page(ui, a, stringResource(R.string.dp_w3_title), footer = {
    StageButton(stringResource(R.string.dp_continue), a.onContinue, enabled = ui.cert != null, trailingIcon = "arrow_forward")
}) {
    Text(stringResource(R.string.dp_w3_body), style = StageBodyMuted)
    StageSelectField(stringResource(R.string.dp_cert_label), ui.cert?.let { certName(it) }, stringResource(R.string.dp_choose), { a.onSheet(WizardSheet.CERT) })
}

// ---------------------------------------------------------------------------------------------------------------- 4. vehicle information
@Composable
private fun InfoPage(ui: WizardUi, a: WizardActions) {
    val req = stringResource(R.string.dp_required)
    val colour = VehicleWizardData.colours.firstOrNull { it.id == ui.colourId }
    Page(ui, a, stringResource(if (ui.moto == true) R.string.dp_w4_title_moto else R.string.dp_w4_title), footer = {
        if (ui.errorText != null) BubuInlineError(ui.errorText)
        StageButton(stringResource(R.string.dp_continue), a.onContinue, loading = ui.submitting, enabled = !ui.offline, trailingIcon = "arrow_forward")
    }) {
        StageSelectField(stringResource(R.string.dp_brand), ui.brand.ifBlank { null }, stringResource(R.string.dp_choose), { a.onSheet(WizardSheet.BRAND) }, error = if (ui.showErrors && ui.brand.isBlank()) req else null)
        BubuTextField(ui.model, a.onModel, label = stringResource(R.string.dp_model), error = if (ui.showErrors && ui.model.isBlank()) req else null)
        StageSelectField(stringResource(R.string.dp_colour), colour?.let { stringResource(it.nameRes) }, stringResource(R.string.dp_choose), { a.onSheet(WizardSheet.COLOUR) }, leadingDot = colour?.swatch, error = if (ui.showErrors && colour == null) req else null)
        BubuTextField(
            ui.year, a.onYear, label = stringResource(R.string.dp_year), placeholder = "2018", keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            error = if (ui.showErrors && !VehicleWizardData.yearOk(ui.year, ui.currentYear)) stringResource(R.string.dp_year_bad, VehicleWizardData.MIN_YEAR, ui.currentYear + 1) else null,
        )
        BubuTextField(ui.plate, a.onPlate, label = stringResource(R.string.dp_plate), error = if (ui.showErrors && !VehicleWizardData.plateOk(ui.plate)) req else null)
    }
}

// ---------------------------------------------------------------------------------------------------------------- 5-7. photos
@Composable
private fun PhotoPage(ui: WizardUi, a: WizardActions, titleRes: Int, bodyRes: Int, photo: PhotoUi, example: Boolean = false, optional: Boolean = false) {
    val done = photo.state == PhotoState.DONE
    val busy = photo.state == PhotoState.UPLOADING
    Page(ui, a, stringResource(titleRes), footer = {
        StageButton(stringResource(R.string.dp_continue), a.onContinue, enabled = done && !busy, trailingIcon = "arrow_forward")
        if (optional && !done) StageTextLink(stringResource(R.string.dp_skip), a.onSkip)
    }) {
        if (optional) Box(Modifier.clip(RoundedCornerShape(999.dp)).background(BubuColor.Lavender).padding(horizontal = 12.dp, vertical = 6.dp)) { Text(stringResource(R.string.dp_optional), style = StageLabel.copy(color = BubuColor.StageDeep, fontSize = 14.sp)) }
        Text(stringResource(bodyRes), style = StageBody)
        if (example && photo.state == PhotoState.EMPTY) ExampleCard(ui.moto == true)
        PreviewCard(photo)
        if (photo.state == PhotoState.ERROR) BubuInlineError(stringResource(R.string.dp_photo_failed))
        if (!done) {
            StageButton(stringResource(R.string.dp_take_photo), a.onCamera, enabled = !busy, leadingIcon = "photo_camera")
            StageButton(stringResource(R.string.dp_pick_gallery), a.onGallery, enabled = !busy, kind = StageButtonKind.Glass, leadingIcon = "upload_file")
        } else {
            StageButton(stringResource(R.string.dp_retake), a.onCamera, kind = StageButtonKind.Glass, leadingIcon = "photo_camera")
            StageTextLink(stringResource(R.string.dp_pick_gallery), a.onGallery)
        }
    }
}

/** Example of a good vehicle photo: BUBU's own drawing with the plate marked, not a photograph. */
@Composable
private fun ExampleCard(moto: Boolean) {
    val shape = RoundedCornerShape(24.dp)
    Column(Modifier.fillMaxWidth().clip(shape).background(BubuColor.Tint).border(1.dp, BubuColor.Lavender, shape).padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(Modifier.fillMaxWidth().height(110.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.size(150.dp, 100.dp)) { translate(size.width / 2f, size.height / 2f + 6.dp.toPx()) { if (moto) drawBubuScooter(size.width * 0.95f) else drawBubuCar(size.width * 0.95f) } }
            Box(Modifier.align(Alignment.BottomEnd).padding(end = 30.dp, bottom = 6.dp).clip(RoundedCornerShape(4.dp)).background(BubuColor.Lime).padding(horizontal = 8.dp, vertical = 3.dp)) { Text("12345 123 16", style = BubuType.mono.copy(color = BubuColor.Ink, fontSize = 12.sp)) }
        }
        Text(stringResource(R.string.dp_example_note), style = StageBodyMuted, maxLines = 3)
    }
}

@Composable
private fun PreviewCard(photo: PhotoUi) {
    if (photo.state == PhotoState.EMPTY || photo.state == PhotoState.ERROR) return
    val shape = RoundedCornerShape(24.dp)
    Box(Modifier.fillMaxWidth().height(190.dp).clip(shape).background(BubuColor.SuccessSoft).border(1.dp, BubuColor.Success, shape), contentAlignment = Alignment.Center) {
        if (photo.preview != null) Image(photo.preview, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        if (photo.state == PhotoState.UPLOADING) Box(Modifier.fillMaxSize().background(Color.White.copy(alpha = 0.6f)), contentAlignment = Alignment.Center) { BubuSpinner(size = 32.dp) }
        else Box(Modifier.align(Alignment.TopEnd).padding(10.dp)) { StageTick(true, 36.dp) }
        if (photo.preview == null && photo.state == PhotoState.DONE) Text(stringResource(R.string.dp_receipt_added), style = StageLabel.copy(color = BubuColor.OnSuccessSoft))
    }
}

// ---------------------------------------------------------------------------------------------------------------- 8. review
@Composable
private fun ReviewPage(ui: WizardUi, a: WizardActions) = Page(ui, a, stringResource(R.string.dp_w8_title), footer = {
    StageButton(stringResource(R.string.dp_send), a.onSend, enabled = ui.sendEnabled && !ui.offline, loading = ui.sending)
}) {
    Text(stringResource(R.string.dp_w8_body), style = StageBodyMuted)
    ui.review.forEachIndexed { i, r -> BubuEnterItem(i) { ReviewLine(r, a) } }
}

@Composable
private fun ReviewLine(r: ReviewRow, a: WizardActions) {
    val shape = RoundedCornerShape(20.dp)
    val ok = r.status == ReviewStatus.OK
    val fix = r.status == ReviewStatus.FIX || r.status == ReviewStatus.MISSING
    Row(
        Modifier.fillMaxWidth().heightIn(min = 64.dp).clip(shape).background(if (fix) BubuColor.DangerSoft.copy(alpha = 0.55f) else BubuColor.Tint)
            .border(1.dp, if (fix) BubuColor.Danger.copy(alpha = 0.45f) else BubuColor.Lavender, shape).pressScale({ a.onFix(r) }).padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        StageTick(ok)
        Column(Modifier.weight(1f)) {
            Text(stringResource(r.titleRes), style = StageLabel.copy(fontWeight = FontWeight.Bold), maxLines = 2)
            val sub = when (r.status) {
                ReviewStatus.FIX -> r.detail ?: stringResource(R.string.dp_fix_data)
                ReviewStatus.MISSING -> stringResource(R.string.dp_add_it)
                ReviewStatus.WAITING -> stringResource(R.string.dp_in_review)
                ReviewStatus.OPTIONAL -> stringResource(R.string.dp_optional)
                ReviewStatus.OK -> r.detail
            }
            if (sub != null) Text(sub, style = StageBody.copy(color = if (fix) BubuColor.Danger else BubuColor.TextSecondary, fontSize = 15.sp, lineHeight = 21.sp), maxLines = 3)
        }
        BubuIcon("chevron_right", size = 22.dp, tint = BubuColor.TextSecondary, mirror = true)
    }
}

// ---------------------------------------------------------------------------------------------------------------- 9. status
@Composable
private fun StatusPage(ui: WizardUi, a: WizardActions) {
    val v = ui.verify
    StagePage(
        title = stringResource(if (v.approved) R.string.dp_w9_title_done else R.string.dp_w9_title), onBack = null, eyebrow = stringResource(R.string.dp_w9_eyebrow),
        footer = { StageButton(stringResource(if (v.approved) R.string.dp_start_driving else R.string.dp_back_home), a.onDone); StageTextLink(stringResource(R.string.dp_contact_support), a.onSupport) },
    ) {
        if (!v.rejectionReason.isNullOrBlank()) StageNotice(v.rejectionReason, danger = true)
        Text(stringResource(R.string.dp_w9_hours, VehicleWizardData.VERIFY_HOURS), style = StageBody.copy(fontWeight = FontWeight.SemiBold))
        Column(verticalArrangement = Arrangement.spacedBy(0.dp)) {
            TimelineStep(stringResource(R.string.dp_t_submitted), null, done = true, last = false)
            TimelineStep(stringResource(R.string.dp_t_notifs), if (v.notificationsOn) null else stringResource(R.string.dp_t_notifs_do), done = v.notificationsOn, last = false, onClick = if (v.notificationsOn) null else a.onNotifications)
            TimelineStep(stringResource(R.string.dp_t_verified), null, done = v.approved, last = true)
        }
        if (v.optionalDocsMissing) StageCard {
            Text(stringResource(R.string.dp_optional_docs), style = StageLabel.copy(fontWeight = FontWeight.Bold, fontSize = 18.sp))
            Text(stringResource(R.string.dp_optional_docs_body), style = StageBodyMuted)
            StageButton(stringResource(R.string.dp_import_docs), a.onOptionalDocs, kind = StageButtonKind.Glass)
        }
    }
}

@Composable
private fun TimelineStep(title: String, action: String?, done: Boolean, last: Boolean, onClick: (() -> Unit)? = null) {
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            StageTick(done)
            if (!last) Box(Modifier.width(2.dp).weight(1f).background(if (done) BubuColor.Success else BubuColor.Lavender))
        }
        Column(Modifier.weight(1f).padding(bottom = if (last) 0.dp else 20.dp).let { if (onClick != null) it.pressScale(onClick) else it }) {
            Text(title, style = StageLabel.copy(fontWeight = FontWeight.Bold, fontSize = 17.sp, color = if (done) BubuColor.Ink else BubuColor.TextSecondary), modifier = Modifier.padding(top = 4.dp), maxLines = 2)
            if (action != null) Text(action, style = StageLabel.copy(color = BubuColor.Electric, fontWeight = FontWeight.Bold), modifier = Modifier.heightIn(min = 48.dp), maxLines = 2)
        }
    }
}

// ---------------------------------------------------------------------------------------------------------------- sheets
@Composable
private fun WizardSheets(ui: WizardUi, a: WizardActions) {
    val close = { a.onSheet(null) }
    StageSheet(ui.sheet == WizardSheet.CAPACITY, close, stringResource(R.string.dp_cap_label)) {
        EngineCapacity.values().forEach { c -> StageSheetOption(capacityName(c), ui.capacity == c, { a.onCapacity(c); close() }) }
    }
    StageSheet(ui.sheet == WizardSheet.CERT, close, stringResource(R.string.dp_cert_label)) {
        CertType.values().forEach { c -> StageSheetOption(certName(c), ui.cert == c, { a.onCert(c); close() }) }
    }
    StageSheet(ui.sheet == WizardSheet.BRAND, close, stringResource(R.string.dp_brand)) { BrandList(ui, a) }
    StageSheet(ui.sheet == WizardSheet.COLOUR, close, stringResource(R.string.dp_colour)) {
        VehicleWizardData.colours.forEach { c -> StageSheetOption(stringResource(c.nameRes), ui.colourId == c.id, { a.onColour(c.id); close() }, leadingDot = c.swatch) }
    }
    StageSheet(ui.sheet == WizardSheet.HELP, close, stringResource(R.string.dp_help)) {
        Text(stringResource(R.string.dp_help_body), style = StageBody)
        StageButton(stringResource(R.string.dp_contact_support), { close(); a.onSupport() }, kind = StageButtonKind.Glass)
    }
}

/** Searchable brand list with A-Z letter headers. A search with no match offers the typed text as the brand. */
@Composable
private fun BrandList(ui: WizardUi, a: WizardActions) {
    BubuTextField(ui.brandQuery, a.onBrandQuery, placeholder = stringResource(R.string.dp_brand_search), leadingIcon = "search")
    val groups = VehicleWizardData.grouped(VehicleWizardData.brands(ui.moto == true), ui.brandQuery)
    groups.forEach { (letter, names) ->
        StageEyebrow(letter, color = BubuColor.Electric, modifier = Modifier.padding(top = 6.dp, start = 4.dp))
        names.forEach { n -> StageSheetOption(n, ui.brand == n, { a.onBrand(n) }) }
    }
    if (groups.isEmpty() && ui.brandQuery.isNotBlank()) StageSheetOption(stringResource(R.string.dp_brand_use, ui.brandQuery.trim()), false, { a.onBrand(ui.brandQuery.trim()) })
}
