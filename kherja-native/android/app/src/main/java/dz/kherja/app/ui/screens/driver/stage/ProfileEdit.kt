package dz.kherja.app.ui.screens.driver.stage

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dz.kherja.app.KherjaApp
import dz.kherja.app.R
import dz.kherja.app.data.model.*
import dz.kherja.app.ui.glass.*
import dz.kherja.app.ui.navigation.AppState
import dz.kherja.app.ui.viewmodel.DriverViewModel
import kotlinx.coroutines.launch

// Profile settings (DRIVER_PAGES_V3.md section 5). Name and photo are verified by BUBU: once the account is verified they are read-only.

data class ProfileEditUi(
    val first: String = "", val last: String = "", val email: String = "", val city: String = "", val phoneMasked: String = "", val verified: Boolean = false,
    val saving: Boolean = false, val saved: Boolean = false, val errorText: String? = null, val offline: Boolean = false, val photoBusy: Boolean = false,
)
data class ProfileEditActions(
    val onBack: () -> Unit = {}, val onFirst: (String) -> Unit = {}, val onLast: (String) -> Unit = {}, val onEmail: (String) -> Unit = {}, val onCity: (String) -> Unit = {},
    val onSave: () -> Unit = {}, val onSupport: () -> Unit = {}, val onPhoto: () -> Unit = {},
)

object ProfileLogic {
    /** First word = first name, the rest = last name (the account stores one full name). */
    fun split(full: String): Pair<String, String> { val p = full.trim().split(Regex("\\s+"), limit = 2); return p.getOrElse(0) { "" } to p.getOrElse(1) { "" } }
    fun join(first: String, last: String) = listOf(first.trim(), last.trim()).filter { it.isNotEmpty() }.joinToString(" ")
    /** Keeps the first two and last two digits: 0550123451 -> 05••••••51. */
    fun mask(phone: String): String { val d = phone.trim(); return if (d.length <= 4) d else d.take(2) + "•".repeat((d.length - 4).coerceAtMost(8)) + d.takeLast(2) }
    fun emailOk(e: String) = e.isBlank() || Regex("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$").matches(e.trim())
    fun canSave(first: String, email: String) = first.isNotBlank() && emailOk(email)
}

@Composable
fun ProfileEditContent(ui: ProfileEditUi, a: ProfileEditActions) {
    StagePage(
        title = stringResource(R.string.dp_pe_title), onBack = a.onBack, eyebrow = stringResource(R.string.dp_pe_eyebrow),
        notice = { if (ui.offline) StageNotice(stringResource(R.string.dp_offline_strip), icon = "wifi_off") },
        footer = {
            if (ui.errorText != null) BubuInlineError(ui.errorText)
            if (ui.saved) Text(stringResource(R.string.dp_pe_saved), style = StageBody.copy(color = BubuColor.Success, fontWeight = FontWeight.SemiBold))
            StageButton(stringResource(R.string.dp_save), a.onSave, enabled = ProfileLogic.canSave(ui.first, ui.email) && !ui.offline, loading = ui.saving)
        },
    ) {
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Box(Modifier.size(96.dp).clip(CircleShape).background(BubuColor.Lavender).border(3.dp, BubuColor.Lilac, CircleShape), contentAlignment = Alignment.Center) {
                Text(ProfileLogic.join(ui.first, ui.last).split(" ").take(2).mapNotNull { it.firstOrNull()?.uppercase() }.joinToString("").ifEmpty { "B" }, style = BubuType.title.copy(color = BubuColor.StageDeep, fontSize = 32.sp))
                if (!ui.verified) Box(Modifier.align(Alignment.BottomEnd).size(34.dp).clip(CircleShape).background(BubuColor.Lime).pressScale(a.onPhoto), contentAlignment = Alignment.Center) {
                    if (ui.photoBusy) BubuSpinner(size = 16.dp, color = BubuColor.Ink) else BubuIcon("photo_camera", size = 18.dp, tint = BubuColor.Ink)
                }
            }
        }
        if (ui.verified) {
            ReadOnlyField(stringResource(R.string.dp_pe_first), ui.first)
            ReadOnlyField(stringResource(R.string.dp_pe_last), ui.last)
            StageNotice(stringResource(R.string.dp_pe_locked), actionText = stringResource(R.string.dp_contact_support), onAction = a.onSupport, icon = "lock")
        } else {
            BubuTextField(ui.first, a.onFirst, label = stringResource(R.string.dp_pe_first), error = if (ui.first.isBlank()) stringResource(R.string.dp_required) else null)
            BubuTextField(ui.last, a.onLast, label = stringResource(R.string.dp_pe_last))
        }
        BubuTextField(ui.email, a.onEmail, label = stringResource(R.string.dp_pe_email), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email), error = if (!ProfileLogic.emailOk(ui.email)) stringResource(R.string.dp_pe_email_bad) else null)
        BubuTextField(ui.city, a.onCity, label = stringResource(R.string.dp_pe_city))
        ReadOnlyField(stringResource(R.string.dp_pe_phone), ui.phoneMasked, ltr = true)
    }
}

@Composable
private fun ReadOnlyField(label: String, value: String, ltr: Boolean = false) {
    val shape = RoundedCornerShape(18.dp)
    Column(Modifier.fillMaxWidth()) {
        Text(label, style = StageLabel.copy(color = BubuColor.TextSecondary, fontWeight = FontWeight.Medium), modifier = Modifier.padding(start = 4.dp, bottom = 6.dp))
        Row(Modifier.fillMaxWidth().heightIn(min = StageButtonHeight).clip(shape).background(BubuColor.Lavender.copy(alpha = 0.55f)).padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(if (ltr) "⁦$value⁩" else value, style = StageBody, modifier = Modifier.weight(1f), maxLines = 1)
            BubuIcon("lock", size = 18.dp, tint = BubuColor.TextSecondary)
        }
    }
}

/** Wiring: PATCH /users/me (full name, e-mail) and PATCH /drivers/me (city); the profile photo goes through the existing document upload (profile_photo). */
@Composable
fun ProfileEditScreen(appState: AppState, driverVm: DriverViewModel, onBack: () -> Unit, onSupport: () -> Unit) {
    val context = LocalContext.current
    val api = remember { (context.applicationContext as KherjaApp).container.api }
    val online by (context.applicationContext as KherjaApp).container.networkMonitor.isOnline.collectAsState()
    val scope = rememberCoroutineScope()
    val driver by driverVm.driver.collectAsState(); val approval by driverVm.approvalStatus.collectAsState()
    val user = appState.currentUser
    val (f0, l0) = remember(user?.fullName) { ProfileLogic.split(user?.fullName ?: driver?.user?.fullName ?: "") }
    var first by remember(f0) { mutableStateOf(f0) }; var last by remember(l0) { mutableStateOf(l0) }
    var email by remember { mutableStateOf("") }; var city by remember(driver?.city) { mutableStateOf(driver?.city ?: "") }
    var saving by remember { mutableStateOf(false) }; var saved by remember { mutableStateOf(false) }; var failed by remember { mutableStateOf(false) }; var photoBusy by remember { mutableStateOf(false) }
    val verified = approval == DriverApprovalStatus.APPROVED
    val camera = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.TakePicturePreview()) { b ->
        if (b != null) scope.launch { photoBusy = true; driverVm.uploadDocumentBitmap(DocumentType.PROFILE_PHOTO, b); photoBusy = false }
    }
    val failText = stringResource(R.string.dp_err_generic)
    ProfileEditContent(
        ProfileEditUi(first, last, email, city, ProfileLogic.mask(user?.phone ?: driver?.user?.phone ?: ""), verified, saving, saved, if (failed) failText else null, !online, photoBusy),
        ProfileEditActions(
            onBack = onBack, onFirst = { first = it; saved = false }, onLast = { last = it; saved = false }, onEmail = { email = it; saved = false }, onCity = { city = it; saved = false }, onSupport = onSupport, onPhoto = { camera.launch(null) },
            onSave = {
                scope.launch {
                    saving = true; failed = false
                    try {
                        // verified accounts never send the name (BUBU verified it); everything else is sent only when it changed
                        val name = if (verified) null else ProfileLogic.join(first, last).takeIf { it != user?.fullName }
                        val mail = email.trim().ifBlank { null }
                        if (name != null || mail != null) appState.signIn(api.updateMyProfile(UpdateProfileRequest(fullName = name, email = mail)))
                        if (city.isNotBlank() && city != driver?.city) api.updateDriverProfile(UpdateDriverRequest(city = city.trim()))
                        driverVm.refresh(); saved = true
                    } catch (e: Exception) { failed = true }
                    saving = false
                }
            },
        )
    )
}
