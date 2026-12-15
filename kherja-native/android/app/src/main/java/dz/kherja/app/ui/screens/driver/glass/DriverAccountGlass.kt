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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.compose.ui.graphics.Brush
import dz.kherja.app.ui.glass.motion.BubuEnterItem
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
    val onEmergencyContacts: (() -> Unit)? = null, val onAccess: () -> Unit = {}, val onEditProfile: () -> Unit = {},
    val onMesh: (() -> Unit)? = null,
    val onGender: (String) -> Unit = {},
)

private class ProfileRowSpec(val icon: String, val title: String, val value: String?, val valueColor: Color, val onClick: () -> Unit, val badge: Int = 0)

@Composable
fun DriverProfileContent(s: DriverProfileUi, a: DriverProfileActions, bottomInset: Dp = dz.kherja.app.ui.glass.bubuNavClearance()) {
    val dash = stringResource(R.string.gd_dash)
    val rows = buildList {
        add(ProfileRowSpec("directions_car", stringResource(R.string.gd_vehicle_details), s.vehicleLine ?: stringResource(R.string.gd_no_vehicle), BubuColor.TextSecondary, a.onVehicle))
        add(ProfileRowSpec("badge", stringResource(R.string.gd_driver_documents), s.docsLine ?: dash, if (s.docsOk) BubuColor.Success else BubuColor.Warning, a.onDocuments))
        add(ProfileRowSpec("account_balance_wallet", stringResource(R.string.dp_wallet_card), stringResource(R.string.dp_tile_wallet_sub), BubuColor.TextSecondary, a.onCommission))
        add(ProfileRowSpec("person", stringResource(R.string.dp_pe_title), null, BubuColor.TextSecondary, a.onEditProfile))
        add(ProfileRowSpec("tune", stringResource(R.string.dp_acc_title), null, BubuColor.TextSecondary, a.onAccess))
        add(ProfileRowSpec("notifications", stringResource(R.string.gd_notifications), null, BubuColor.TextSecondary, a.onNotifications, badge = s.unread))
        add(ProfileRowSpec("translate", stringResource(R.string.gd_language_support), s.languageLine, BubuColor.TextSecondary, a.onLanguage))
        add(ProfileRowSpec("shield", stringResource(R.string.gd_account_security), null, BubuColor.TextSecondary, a.onSecurity))
        a.onEmergencyContacts?.let { add(ProfileRowSpec("contacts", stringResource(R.string.v2_ec_title), null, BubuColor.TextSecondary, it)) }
        a.onMesh?.let { add(ProfileRowSpec("bluetooth_searching", stringResource(R.string.mesh_hub_title), null, BubuColor.TextSecondary, it)) }
        add(ProfileRowSpec("settings", stringResource(R.string.gd_settings), null, BubuColor.TextSecondary, a.onSettings))
    }
    Column(Modifier.fillMaxSize().background(BubuColor.Background).verticalScroll(rememberScrollState()).padding(bottom = bottomInset)) {
        NBHeader(title = "", onBack = null) {
            BubuEnterItem(0) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    Box(
                        Modifier.size(84.dp).clip(CircleShape).background(Brush.linearGradient(listOf(BubuColor.BlueSoft, BubuColor.Blue))).border(4.dp, Color.White, CircleShape),
                        contentAlignment = Alignment.Center
                    ) { Text(initialsOf(s.name), style = BubuType.title.copy(color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 30.sp), maxLines = 1) }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(s.name.ifBlank { dash }, style = BubuType.title.copy(color = BubuColor.Navy, fontWeight = FontWeight.ExtraBold, fontSize = 26.sp), maxLines = 2)
                        if (s.phone.isNotBlank()) Text(s.phone, style = BubuType.body.copy(color = NBPalette.Muted), maxLines = 1)
                        val meta = listOfNotNull(s.rating?.takeIf { it > 0 }?.let { "%.1f \u2605".format(java.util.Locale.US, it) }, s.trips.takeIf { it > 0 }?.let { stringResource(R.string.gd_trips_count, it) }).joinToString(" \u00B7 ")
                        if (meta.isNotBlank()) Box(Modifier.clip(RoundedCornerShape(BubuRadius.Pill)).background(BubuColor.Navy.copy(alpha = 0.05f)).padding(horizontal = 12.dp, vertical = 5.dp)) {
                            Text(meta, style = BubuType.label.copy(color = BubuColor.Navy, fontWeight = FontWeight.Bold, fontSize = 13.sp), maxLines = 1)
                        }
                        if (s.approvalText != null) StatusBadge(s.approvalText, if (s.verified) BubuStatus.Success else BubuStatus.Warning)
                    }
                }
            }
        }
        Column(Modifier.padding(horizontal = 20.dp).padding(top = 16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            DriverOfflineStrip(s.offline)
            if (s.gender != null) BubuEnterItem(1) { GenderCard(s, a.onGender) }
            BubuEnterItem(2) {
                NBGroupCard {
                    rows.forEachIndexed { i, r -> NBGroupRow(r.icon, r.title, r.onClick, value = r.value, valueColor = r.valueColor, badge = r.badge, divider = i > 0) }
                }
            }
            BubuEnterItem(3) {
                val shape = RoundedCornerShape(28.dp)
                Row(
                    Modifier.fillMaxWidth().bubuShadow(y = 4.dp, blur = 16.dp, shape = shape, color = BubuColor.Navy, alpha = 0.06f).clip(shape).background(Color.White)
                        .pressScale(a.onSignOut).heightIn(min = 56.dp).padding(horizontal = 18.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally)
                ) {
                    BubuIcon("logout", size = 20.dp, tint = BubuColor.Danger)
                    Text(stringResource(R.string.gd_sign_out), style = BubuType.bodyLg.copy(color = BubuColor.Danger, fontWeight = FontWeight.Bold), maxLines = 2)
                }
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

// ============================================================================ D65 / D68 — vehicle details (Stitch d65_vehicle_details)
data class VehicleDocRow(val titleRes: Int, val status: String?)

data class DriverVehicleUi(
    val title: String = "", val subtitle: String = "", val plate: String = "", val moto: Boolean = false, val docs: List<VehicleDocRow> = emptyList(),
    val loading: Boolean = false, val error: String? = null, val offline: Boolean = false,
)

@Composable
fun DriverVehicleContent(s: DriverVehicleUi, onEdit: () -> Unit, onBack: () -> Unit, onRetry: () -> Unit) {
    val ready = !s.loading && s.error == null
    NBDriverPage(
        title = stringResource(R.string.gd_vehicle_details), onBack = onBack, centered = false, backDescription = stringResource(R.string.gd_back), notice = { DriverOfflineStrip(s.offline) },
        footer = { NBButton(stringResource(R.string.gd_update_vehicle), onEdit, enabled = !s.offline) }
    ) {
        if (s.loading) { SkeletonCard(lines = 3); return@NBDriverPage }
        if (s.error != null) { ErrorState(s.error, retryText = stringResource(R.string.gd_retry), onRetry = onRetry); return@NBDriverPage }
        // board "Mon véhicule": glass hero with the art, the type (violet glass = yours), then the details as white cards
        BubuEnterItem(0) { DriverVehicleArt(moto = s.moto, height = 150.dp, description = stringResource(R.string.dv_vehicle_art)) }
        BubuEnterItem(1) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                listOf(false to R.string.vehicle_car, true to R.string.vehicle_motorcycle).forEach { (isMoto, res) ->
                    val on = s.moto == isMoto
                    Box(Modifier.weight(1f).heightIn(min = 48.dp).then(if (on) Modifier.violetGlass(RoundedCornerShape(20.dp)) else Modifier.bubuShadow(y = 8.dp, blur = 22.dp, shape = RoundedCornerShape(20.dp), color = BubuColor.ShadowNavy, alpha = 0.08f).clip(RoundedCornerShape(20.dp)).background(Color.White)),
                        contentAlignment = Alignment.Center) {
                        Text(stringResource(res), style = BubuType.label.copy(color = if (on) Color.White else BubuColor.TextPrimary, fontWeight = FontWeight.Bold), maxLines = 1)
                    }
                }
            }
        }
        BubuEnterItem(2) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (s.title.isNotBlank()) LabeledCardRow(stringResource(if (s.moto) R.string.gd_moto_make else R.string.gd_make), s.title)
                if (s.subtitle.isNotBlank()) LabeledCardRow(stringResource(R.string.gd_year) + " · " + stringResource(R.string.gd_color), s.subtitle)
                if (s.plate.isNotBlank()) LabeledCardRow(stringResource(R.string.gd_plate), s.plate)
            }
        }
        BubuEnterItem(3) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(stringResource(R.string.gd_vehicle_docs).uppercase(), style = BubuType.labelSm.copy(color = BubuColor.TextSecondary, letterSpacing = 0.5.sp))
                if (false) Text(stringResource(R.string.gd_vehicle_docs), style = BubuType.section.copy(fontWeight = FontWeight.Bold))
                s.docs.forEach { d ->
                    NBListRow(
                        stringResource(d.titleRes), icon = "description",
                        trailing = {
                            StatusBadge(
                                stringResource(when (d.status) { "approved" -> R.string.gd_doc_st_approved; "rejected" -> R.string.gd_doc_st_rejected; "pending" -> R.string.gd_doc_st_review; else -> R.string.gd_doc_st_missing }),
                                when (d.status) { "approved" -> BubuStatus.Success; "rejected" -> BubuStatus.Danger; "pending" -> BubuStatus.Warning; else -> BubuStatus.Neutral }
                            )
                        }
                    )
                }
            }
        }
    }
}

// ============================================================================ D73 — language & support (Stitch d68_language_support)
data class DriverSupportUi(val language: String = "en", val offline: Boolean = false)

@Composable
fun DriverSupportContent(s: DriverSupportUi, onLanguage: (String) -> Unit, onChat: () -> Unit, onTickets: () -> Unit, onBack: () -> Unit) {
    NBDriverPage(
        title = stringResource(R.string.gd_language_support), onBack = onBack, centered = false, backDescription = stringResource(R.string.gd_back), notice = { DriverOfflineStrip(s.offline) },
        footer = {
            NBButton(stringResource(R.string.gd_chat_support), onChat, leadingIcon = "chat")
            NBButton(stringResource(R.string.gd_my_tickets), onTickets, style = BubuButtonStyle.Glass, compact = true)
        }
    ) {
        BubuEnterItem(0) {
            WhiteCard(padding = 18.dp) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    NBIconTile("translate", size = 40.dp)
                    Text(stringResource(R.string.gd_app_language), style = BubuType.bodyLg.copy(fontWeight = FontWeight.Bold), modifier = Modifier.weight(1f))
                }
                Spacer(Modifier.height(14.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    BubuChoiceChip("English", s.language == "en", { onLanguage("en") })
                    BubuChoiceChip("Fran\u00E7ais", s.language == "fr", { onLanguage("fr") })
                    BubuChoiceChip("\u0627\u0644\u0639\u0631\u0628\u064A\u0629", s.language == "ar", { onLanguage("ar") })
                }
            }
        }
    }
}

// ============================================================================ D75 — account security
data class DriverSecurityUi(val phone: String = "", val offline: Boolean = false, val confirmSignOut: Boolean = false)

@Composable
fun DriverSecurityContent(s: DriverSecurityUi, onSignOut: () -> Unit, onConfirmSignOut: () -> Unit, onDismiss: () -> Unit, onPrivacy: () -> Unit, onDelete: () -> Unit, onBack: () -> Unit) {
    NBDriverPage(title = stringResource(R.string.gd_account_security), onBack = onBack, centered = false, backDescription = stringResource(R.string.gd_back), notice = { DriverOfflineStrip(s.offline) }) {
        BubuEnterItem(0) {
            WhiteCard {
                Text(stringResource(R.string.gd_sec_login), style = BubuType.label)
                Text(s.phone.ifBlank { stringResource(R.string.gd_dash) }, style = BubuType.mono.copy(fontSize = 18.sp), modifier = Modifier.padding(top = 4.dp))
                Text(stringResource(R.string.gd_sec_login_body), style = BubuType.bodySm, modifier = Modifier.padding(top = 8.dp))
            }
        }
        BubuEnterItem(1) {
            NBGroupCard {
                NBGroupRow("privacy_tip", stringResource(R.string.gd_privacy), onPrivacy, divider = false)
                NBGroupRow("logout", stringResource(R.string.gd_sign_out), onSignOut, danger = true)
                NBGroupRow("delete", stringResource(R.string.gd_delete_account), onDelete, value = stringResource(R.string.gd_delete_account_sub), danger = true)
            }
        }
    }
    if (s.confirmSignOut) BubuDialog(
        stringResource(R.string.gd_sign_out_q), onDismiss, message = stringResource(R.string.gd_sign_out_body), icon = "logout", destructive = true,
        confirmText = stringResource(R.string.gd_sign_out), onConfirm = onConfirmSignOut, dismissText = stringResource(R.string.gd_cancel)
    )
}

/** Board detail row: muted label left, bold value right, on a white card. */
@Composable
private fun LabeledCardRow(label: String, value: String) {
    val shape = RoundedCornerShape(22.dp)
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).bubuShadow(y = 8.dp, blur = 22.dp, shape = shape, color = BubuColor.ShadowNavy, alpha = 0.08f).clip(shape).background(Color.White).padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(label, style = BubuType.body.copy(color = BubuColor.TextSecondary), modifier = Modifier.weight(1f), maxLines = 2)
        Text(value, style = BubuType.label.copy(fontWeight = FontWeight.Bold), maxLines = 2, textAlign = androidx.compose.ui.text.style.TextAlign.End)
    }
}
