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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.heightIn
import dz.kherja.app.R
import dz.kherja.app.ui.glass.*

// ============================================================================ D64 — driver profile (Stitch d63_driver_profile)
data class DriverProfileUi(
    val name: String = "", val phone: String = "", val rating: Double? = null, val trips: Int = 0, val verified: Boolean = false,
    val approvalText: String? = null, val vehicleLine: String? = null, val docsLine: String? = null, val docsOk: Boolean = false,
    val commissionLine: String? = null, val languageLine: String = "", val loading: Boolean = false, val offline: Boolean = false, val unread: Int = 0,
    /** Women-driver option (capability `women_driver_option`): null hides the whole card. Else the self-declared value: female | male | unspecified | "" (not set). */
    val gender: String? = null, val genderVerified: Boolean = false, val genderBusy: Boolean = false, val genderError: Boolean = false, val genderSaved: Boolean = false,
)

data class DriverProfileActions(
    val onVehicle: () -> Unit = {}, val onDocuments: () -> Unit = {}, val onCommission: () -> Unit = {}, val onLanguage: () -> Unit = {},
    val onNotifications: () -> Unit = {}, val onSecurity: () -> Unit = {}, val onSettings: () -> Unit = {}, val onSignOut: () -> Unit = {},
    val onEmergencyContacts: (() -> Unit)? = null,
    val onMesh: (() -> Unit)? = null,
    val onGender: (String) -> Unit = {},
)

@Composable
fun DriverProfileContent(s: DriverProfileUi, a: DriverProfileActions, bottomInset: Dp = 112.dp) {
    BubuBackground {
        Column(Modifier.fillMaxSize().statusBarsPadding().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(top = 24.dp, bottom = bottomInset), verticalArrangement = Arrangement.spacedBy(24.dp)) {
            DriverOfflineStrip(s.offline)
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(Modifier.size(80.dp).bubuShadow(shape = CircleShape).clip(CircleShape).background(BubuColor.Card).border(4.dp, Color.White, CircleShape), contentAlignment = Alignment.Center) {
                    Text(initialsOf(s.name), style = BubuType.title.copy(color = BubuColor.Blue))
                }
                Text(s.name.ifBlank { stringResource(R.string.gd_dash) }, style = BubuType.title, maxLines = 1)
                val meta = listOfNotNull(s.phone.takeIf { it.isNotBlank() }, s.rating?.takeIf { it > 0 }?.let { "%.1f ★".format(java.util.Locale.US, it) }, s.trips.takeIf { it > 0 }?.let { stringResource(R.string.gd_trips_count, it) }).joinToString(" • ")
                if (meta.isNotBlank()) Text(meta, style = BubuType.body.copy(color = BubuColor.TextSecondary), maxLines = 1)
                if (s.approvalText != null) StatusBadge(s.approvalText, if (s.verified) BubuStatus.Success else BubuStatus.Warning)
            }
            if (s.gender != null) GenderCard(s, a.onGender)
            WhiteCard(padding = 0.dp) {
                ProfileRow("directions_car", stringResource(R.string.gd_vehicle_details), s.vehicleLine ?: stringResource(R.string.gd_no_vehicle), BubuColor.TextSecondary, a.onVehicle)
                Div()
                ProfileRow("badge", stringResource(R.string.gd_driver_documents), s.docsLine ?: stringResource(R.string.gd_dash), if (s.docsOk) BubuColor.Success else BubuColor.Warning, a.onDocuments)
                Div()
                ProfileRow("payments", stringResource(R.string.gd_commission_settlements), s.commissionLine ?: stringResource(R.string.gd_commission_methods), BubuColor.TextSecondary, a.onCommission)
                Div()
                ProfileRow("notifications", stringResource(R.string.gd_notifications), null, BubuColor.TextSecondary, a.onNotifications, badge = s.unread)
                Div()
                ProfileRow("translate", stringResource(R.string.gd_language_support), s.languageLine, BubuColor.TextSecondary, a.onLanguage)
                Div()
                ProfileRow("shield", stringResource(R.string.gd_account_security), null, BubuColor.TextSecondary, a.onSecurity)
                Div()
                a.onEmergencyContacts?.let { ProfileRow("contacts", stringResource(R.string.v2_ec_title), null, BubuColor.TextSecondary, it); Div() }
                a.onMesh?.let { ProfileRow("bluetooth_searching", stringResource(R.string.mesh_hub_title), null, BubuColor.TextSecondary, it); Div() }
                ProfileRow("settings", stringResource(R.string.gd_settings), null, BubuColor.TextSecondary, a.onSettings)
                Div()
                ProfileRow("logout", stringResource(R.string.gd_sign_out), null, BubuColor.TextSecondary, a.onSignOut, danger = true)
            }
        }
    }
}

/** Self-declared gender (optional, private). Women-driver requests need female + staff verification; the card says which of the two is missing. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun GenderCard(s: DriverProfileUi, onGender: (String) -> Unit) {
    WhiteCard(padding = 16.dp) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(stringResource(R.string.dv_gender_title), style = BubuType.label)
            androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("female" to R.string.dv_gender_female, "male" to R.string.dv_gender_male, "unspecified" to R.string.dv_gender_unspecified).forEach { (v, label) ->
                    BubuChoiceChip(stringResource(label), s.gender == v, { if (!s.genderBusy && s.gender != v && !s.offline) onGender(v) })
                }
            }
            Text(stringResource(R.string.dv_gender_privacy), style = BubuType.bodySm.copy(color = BubuColor.TextSecondary))
            when {
                s.genderError -> BubuInlineError(stringResource(R.string.dv_gender_failed))
                s.gender == "female" && s.genderVerified -> StatusBadge(stringResource(R.string.dv_gender_active), BubuStatus.Success)
                s.gender == "female" -> Text(stringResource(R.string.dv_gender_pending), style = BubuType.bodySm.copy(color = BubuColor.Warning))
                s.genderSaved -> Text(stringResource(R.string.dv_gender_saved_reset), style = BubuType.bodySm.copy(color = BubuColor.TextSecondary))
            }
        }
    }
}

@Composable
private fun Div() = Box(Modifier.fillMaxWidth().height(1.dp).background(BubuColor.OutlineVariant.copy(alpha = 0.35f)))

@Composable
private fun ProfileRow(icon: String, title: String, sub: String?, subColor: Color, onClick: () -> Unit, danger: Boolean = false, badge: Int = 0) {
    Row(Modifier.fillMaxWidth().pressScale(onClick).heightIn(min = 56.dp).padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        BubuIcon(icon, size = 24.dp, tint = if (danger) BubuColor.Burgundy else BubuColor.Blue)
        Column(Modifier.weight(1f)) {
            Text(title, style = BubuType.section.copy(color = if (danger) BubuColor.Burgundy else BubuColor.Navy), maxLines = 2)
            if (sub != null) Text(sub, style = BubuType.body.copy(color = subColor), maxLines = 2)
        }
        if (badge > 0) BubuBadge(badge)
        BubuIcon("chevron_right", size = 22.dp, tint = BubuColor.TextSecondary, mirror = true)
    }
}

// ============================================================================ D65 / D68 — vehicle details (Stitch d65_vehicle_details)
data class VehicleDocRow(val titleRes: Int, val status: String?)

data class DriverVehicleUi(
    val title: String = "", val subtitle: String = "", val plate: String = "", val moto: Boolean = false, val docs: List<VehicleDocRow> = emptyList(),
    val loading: Boolean = false, val error: String? = null, val offline: Boolean = false,
)

@Composable
fun DriverVehicleContent(s: DriverVehicleUi, onEdit: () -> Unit, onBack: () -> Unit, onRetry: () -> Unit) {
    DriverFormPage(
        title = stringResource(R.string.gd_vehicle_details), onBack = onBack, centered = false, backDescription = stringResource(R.string.gd_back), notice = { DriverOfflineStrip(s.offline) },
        footer = { DriverButton(stringResource(R.string.gd_update_vehicle), onEdit, enabled = !s.offline) }
    ) {
        if (s.loading) { SkeletonCard(lines = 3); return@DriverFormPage }
        if (s.error != null) { ErrorState(s.error, retryText = stringResource(R.string.gd_retry), onRetry = onRetry); return@DriverFormPage }
        WhiteCard(padding = 16.dp) {
            DriverVehicleArt(moto = s.moto, height = 120.dp, description = stringResource(R.string.dv_vehicle_art))
            Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) { Text(s.title, style = BubuType.heading.copy(fontSize = androidx.compose.ui.unit.TextUnit(20f, androidx.compose.ui.unit.TextUnitType.Sp)), maxLines = 2); Text(s.subtitle, style = BubuType.body.copy(color = BubuColor.TextSecondary), maxLines = 1) }
                if (s.plate.isNotBlank()) Box(Modifier.clip(RoundedCornerShape(BubuRadius.Pill)).background(BubuColor.LightBlue).padding(horizontal = 16.dp, vertical = 10.dp)) { Text(s.plate, style = BubuType.mono.copy(fontSize = androidx.compose.ui.unit.TextUnit(16f, androidx.compose.ui.unit.TextUnitType.Sp)), maxLines = 1) }
            }
        }
        WhiteCard(padding = 16.dp) {
            Text(stringResource(R.string.gd_vehicle_docs), style = BubuType.label)
            Spacer(Modifier.height(10.dp))
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                s.docs.forEach { d ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(d.titleRes), style = BubuType.bodyLg.copy(color = BubuColor.TextSecondary), modifier = Modifier.weight(1f))
                        StatusBadge(
                            stringResource(when (d.status) { "approved" -> R.string.gd_doc_st_approved; "rejected" -> R.string.gd_doc_st_rejected; "pending" -> R.string.gd_doc_st_review; else -> R.string.gd_doc_st_missing }),
                            when (d.status) { "approved" -> BubuStatus.Success; "rejected" -> BubuStatus.Danger; "pending" -> BubuStatus.Warning; else -> BubuStatus.Neutral }
                        )
                    }
                }
            }
        }
    }
}

// ============================================================================ D73 — language & support (Stitch d68_language_support)
data class DriverSupportUi(val language: String = "en", val offline: Boolean = false)

@Composable
fun DriverSupportContent(s: DriverSupportUi, onLanguage: (String) -> Unit, onChat: () -> Unit, onTickets: () -> Unit, onBack: () -> Unit) {
    DriverFormPage(
        title = stringResource(R.string.gd_language_support), onBack = onBack, centered = false, backDescription = stringResource(R.string.gd_back), notice = { DriverOfflineStrip(s.offline) },
        footer = {
            DriverButton(stringResource(R.string.gd_chat_support), onChat)
            DriverButton(stringResource(R.string.gd_my_tickets), onTickets, style = BubuButtonStyle.Destructive.let { BubuButtonStyle.Glass }, compact = true)
        }
    ) {
        Spacer(Modifier.height(16.dp))
        WhiteCard(padding = 16.dp) {
            Text(stringResource(R.string.gd_app_language), style = BubuType.body)
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BubuChoiceChip("English", s.language == "en", { onLanguage("en") })
                BubuChoiceChip("Français", s.language == "fr", { onLanguage("fr") })
                BubuChoiceChip("العربية", s.language == "ar", { onLanguage("ar") })
            }
        }
    }
}

// ============================================================================ D75 — account security
data class DriverSecurityUi(val phone: String = "", val offline: Boolean = false, val confirmSignOut: Boolean = false)

@Composable
fun DriverSecurityContent(s: DriverSecurityUi, onSignOut: () -> Unit, onConfirmSignOut: () -> Unit, onDismiss: () -> Unit, onPrivacy: () -> Unit, onDelete: () -> Unit, onBack: () -> Unit) {
    DriverFormPage(title = stringResource(R.string.gd_account_security), onBack = onBack, centered = false, backDescription = stringResource(R.string.gd_back), notice = { DriverOfflineStrip(s.offline) }) {
        WhiteCard {
            Text(stringResource(R.string.gd_sec_login), style = BubuType.label)
            Text(s.phone.ifBlank { stringResource(R.string.gd_dash) }, style = BubuType.mono, modifier = Modifier.padding(top = 4.dp))
            Text(stringResource(R.string.gd_sec_login_body), style = BubuType.bodySm, modifier = Modifier.padding(top = 8.dp))
        }
        WhiteCard(padding = 0.dp) {
            ProfileRow("privacy_tip", stringResource(R.string.gd_privacy), null, BubuColor.TextSecondary, onPrivacy)
            Div()
            ProfileRow("logout", stringResource(R.string.gd_sign_out), null, BubuColor.TextSecondary, onSignOut, danger = true)
            Div()
            ProfileRow("delete", stringResource(R.string.gd_delete_account), stringResource(R.string.gd_delete_account_sub), BubuColor.TextSecondary, onDelete, danger = true)
        }
    }
    if (s.confirmSignOut) BubuDialog(
        stringResource(R.string.gd_sign_out_q), onDismiss, message = stringResource(R.string.gd_sign_out_body), icon = "logout", destructive = true,
        confirmText = stringResource(R.string.gd_sign_out), onConfirm = onConfirmSignOut, dismissText = stringResource(R.string.gd_cancel)
    )
}
