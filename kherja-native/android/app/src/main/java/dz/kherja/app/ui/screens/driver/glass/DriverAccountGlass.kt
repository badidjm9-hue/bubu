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
import dz.kherja.app.R
import dz.kherja.app.ui.glass.*

// ============================================================================ D64 — driver profile (Stitch d63_driver_profile)
data class DriverProfileUi(
    val name: String = "", val phone: String = "", val rating: Double? = null, val trips: Int = 0, val verified: Boolean = false,
    val approvalText: String? = null, val vehicleLine: String? = null, val docsLine: String? = null, val docsOk: Boolean = false,
    val commissionLine: String? = null, val languageLine: String = "", val loading: Boolean = false, val offline: Boolean = false, val unread: Int = 0,
)

data class DriverProfileActions(
    val onVehicle: () -> Unit = {}, val onDocuments: () -> Unit = {}, val onCommission: () -> Unit = {}, val onLanguage: () -> Unit = {},
    val onNotifications: () -> Unit = {}, val onSecurity: () -> Unit = {}, val onSettings: () -> Unit = {}, val onSignOut: () -> Unit = {},
)

@Composable
fun DriverProfileContent(s: DriverProfileUi, a: DriverProfileActions, bottomInset: Dp = 112.dp) {
    BubuBackground {
        Column(Modifier.fillMaxSize().statusBarsPadding().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(top = 24.dp, bottom = bottomInset), verticalArrangement = Arrangement.spacedBy(24.dp)) {
            DriverOfflineStrip(s.offline)
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(Modifier.size(80.dp).bubuShadow(shape = CircleShape).clip(CircleShape).background(Color.White).border(4.dp, Color.White, CircleShape), contentAlignment = Alignment.Center) {
                    Text(initialsOf(s.name), style = BubuType.title.copy(color = BubuColor.Blue))
                }
                Text(s.name.ifBlank { stringResource(R.string.gd_dash) }, style = BubuType.title, maxLines = 1)
                val meta = listOfNotNull(s.phone.takeIf { it.isNotBlank() }, s.rating?.takeIf { it > 0 }?.let { "%.1f ★".format(java.util.Locale.US, it) }, s.trips.takeIf { it > 0 }?.let { stringResource(R.string.gd_trips_count, it) }).joinToString(" • ")
                if (meta.isNotBlank()) Text(meta, style = BubuType.body.copy(color = BubuColor.TextSecondary), maxLines = 1)
                if (s.approvalText != null) StatusBadge(s.approvalText, if (s.verified) BubuStatus.Success else BubuStatus.Warning)
            }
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
                ProfileRow("settings", stringResource(R.string.gd_settings), null, BubuColor.TextSecondary, a.onSettings)
                Div()
                ProfileRow("logout", stringResource(R.string.gd_sign_out), null, BubuColor.TextSecondary, a.onSignOut, danger = true)
            }
        }
    }
}

@Composable
private fun Div() = Box(Modifier.fillMaxWidth().height(1.dp).background(BubuColor.OutlineVariant.copy(alpha = 0.35f)))

@Composable
private fun ProfileRow(icon: String, title: String, sub: String?, subColor: Color, onClick: () -> Unit, danger: Boolean = false, badge: Int = 0) {
    Row(Modifier.fillMaxWidth().pressScale(onClick, pressed = 0.99f).padding(horizontal = 16.dp, vertical = 16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        BubuIcon(icon, size = 24.dp, tint = if (danger) BubuColor.Burgundy else BubuColor.Blue)
        Column(Modifier.weight(1f)) {
            Text(title, style = BubuType.section.copy(color = if (danger) BubuColor.Burgundy else BubuColor.Navy), maxLines = 1)
            if (sub != null) Text(sub, style = BubuType.body.copy(color = subColor), maxLines = 1)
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
        footer = { BubuButton(stringResource(R.string.gd_update_vehicle), onEdit, height = 52.dp, enabled = !s.offline) }
    ) {
        if (s.loading) { SkeletonCard(lines = 3); return@DriverFormPage }
        if (s.error != null) { ErrorState(s.error, retryText = stringResource(R.string.gd_retry), onRetry = onRetry); return@DriverFormPage }
        WhiteCard(padding = 16.dp) {
            Box(Modifier.fillMaxWidth().height(160.dp).clip(RoundedCornerShape(BubuRadius.Lg))) {
                BubuIllustration(if (s.moto) "photo_courier_panel" else "photo_car_road", Modifier.fillMaxSize(), ContentScale.Crop)
            }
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
        WhiteCard(padding = 16.dp) {
            Text(stringResource(R.string.gd_service_modes), style = BubuType.label)
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!s.moto) DriverChip(stringResource(R.string.gd_mode_car_rides))
                DriverChip(stringResource(R.string.gd_mode_pin_parcels))
                if (s.moto) DriverChip(stringResource(R.string.gd_mode_moto_food), bg = BubuColor.LightBurgundy, fg = BubuColor.OnLightBurgundy)
            }
        }
    }
}

// ============================================================================ D73 — language & support (Stitch d68_language_support)
data class DriverSupportUi(val language: String = "en", val offline: Boolean = false)

@Composable
fun DriverSupportContent(s: DriverSupportUi, onLanguage: (String) -> Unit, onTopic: (Int) -> Unit, onChat: () -> Unit, onTickets: () -> Unit, onBack: () -> Unit) {
    DriverFormPage(
        title = stringResource(R.string.gd_language_support), onBack = onBack, centered = false, backDescription = stringResource(R.string.gd_back), notice = { DriverOfflineStrip(s.offline) },
        footer = {
            BubuButton(stringResource(R.string.gd_chat_support), onChat, height = 52.dp)
            BubuButton(stringResource(R.string.gd_my_tickets), onTickets, style = BubuButtonStyle.Destructive.let { BubuButtonStyle.Glass }, height = 48.dp)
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
        WhiteCard(padding = 0.dp) {
            listOf(R.string.gd_topic_commission, R.string.gd_topic_pin, R.string.gd_topic_docs).forEachIndexed { i, r ->
                Row(Modifier.fillMaxWidth().pressScale({ onTopic(i) }, pressed = 0.99f).padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(r), style = BubuType.label, modifier = Modifier.weight(1f))
                    BubuIcon("chevron_right", size = 22.dp, tint = BubuColor.TextSecondary, mirror = true)
                }
                if (i < 2) Box(Modifier.fillMaxWidth().height(1.dp).background(BubuColor.OutlineVariant.copy(alpha = 0.35f)))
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
