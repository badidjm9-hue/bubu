@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package dz.kherja.app.ui.screens.passenger.glass

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dz.kherja.app.R
import dz.kherja.app.ui.glass.BubuButton
import dz.kherja.app.ui.glass.BubuButtonStyle
import dz.kherja.app.ui.glass.BubuColor
import dz.kherja.app.ui.glass.BubuIcon
import dz.kherja.app.ui.glass.BubuInlineError
import dz.kherja.app.ui.glass.BubuNoticeBanner
import dz.kherja.app.ui.glass.BubuPage
import dz.kherja.app.ui.glass.BubuRadius
import dz.kherja.app.ui.glass.BubuStatus
import dz.kherja.app.ui.glass.BubuTextButton
import dz.kherja.app.ui.glass.BubuTextField
import dz.kherja.app.ui.glass.BubuType
import dz.kherja.app.ui.glass.BubuValidation
import dz.kherja.app.ui.glass.GlassCard
import dz.kherja.app.ui.glass.GlassListRow
import dz.kherja.app.ui.glass.NBDarkCodeBoxes
import dz.kherja.app.ui.glass.NBDarkPage
import dz.kherja.app.ui.glass.NBErrorOnDark
import dz.kherja.app.ui.glass.NBHeroSheetPage
import dz.kherja.app.ui.glass.NBLightPage
import dz.kherja.app.ui.glass.NBMuted
import dz.kherja.app.ui.glass.NBPanel
import dz.kherja.app.ui.glass.NBPanelLine
import dz.kherja.app.ui.glass.ServiceTile
import dz.kherja.app.ui.glass.StatusBadge
import dz.kherja.app.ui.glass.Text
import dz.kherja.app.ui.glass.bubuShadow
import dz.kherja.app.ui.glass.pressScale

// ============================================================================ P08 — login (Night Blue: dark hero + white sheet)
data class LoginUiState(val phone: String = "", val phoneError: Boolean = false, val loading: Boolean = false, val serverError: String? = null, val offline: Boolean = false, /** non-null only when GET /config/capabilities says tester_mode is on */ val testerPhone: String? = null)
data class LoginActions(
    val onPhone: (String) -> Unit = {}, val onContinue: () -> Unit = {}, val onCreateAccount: () -> Unit = {}, val onBack: (() -> Unit)? = null,
    val onTerms: () -> Unit = {}, val onPrivacy: () -> Unit = {}, val onTester: () -> Unit = {},
)

@Composable
fun BubuWordPill() {
    Row(Modifier.clip(RoundedCornerShape(BubuRadius.Pill)).background(BubuColor.Card.copy(alpha = 0.9f)).border(1.dp, BubuColor.Hairline, RoundedCornerShape(BubuRadius.Pill)).padding(horizontal = 14.dp, vertical = 4.dp)) {
        Text("BU", style = BubuType.label.copy(color = BubuColor.Blue)); Text("BU", style = BubuType.label.copy(color = BubuColor.Burgundy))
    }
}

@Composable
private fun TermsFooter(onTerms: () -> Unit, onPrivacy: () -> Unit) {
    val terms = stringResource(R.string.gs_terms_link); val privacy = stringResource(R.string.gs_privacy_link)
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(stringResource(R.string.gs_terms_agree), style = BubuType.bodySm.copy(color = BubuColor.TextSecondary), textAlign = TextAlign.Center)
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Text(terms, style = BubuType.bodySm.copy(color = BubuColor.Blue, fontWeight = FontWeight.W600, textDecoration = TextDecoration.Underline), modifier = Modifier.heightIn(min = 32.dp).wrapContentHeight(Alignment.CenterVertically).pressScale(onTerms))
            Text(privacy, style = BubuType.bodySm.copy(color = BubuColor.Blue, fontWeight = FontWeight.W600, textDecoration = TextDecoration.Underline), modifier = Modifier.heightIn(min = 32.dp).wrapContentHeight(Alignment.CenterVertically).pressScale(onPrivacy))
        }
    }
}

/** Big bold screen title + grey sub line, as on the artboards (30-32 sp, 800). */
@Composable
private fun AuthTitle(title: String, sub: String?, size: Int = 30) {
    Column {
        Text(title, style = BubuType.display.copy(fontSize = size.sp, lineHeight = (size + 5).sp, fontWeight = FontWeight.W800, color = BubuColor.Navy))
        if (sub != null) Text(sub, style = BubuType.bodyLg.copy(fontSize = 15.sp, color = BubuColor.TextSecondary), modifier = Modifier.padding(top = 8.dp))
    }
}

@Composable
fun LoginContent(state: LoginUiState, actions: LoginActions) {
    NBHeroSheetPage(
        actions.onBack, stringResource(R.string.gs_back),
        footer = {
            BubuButton(stringResource(R.string.gs_continue), actions.onContinue, loading = state.loading, enabled = !state.offline, trailingIcon = "arrow_forward", height = 60.dp)
            BubuTextButton(stringResource(R.string.gs_no_account), actions.onCreateAccount, modifier = Modifier.fillMaxWidth())
            TermsFooter(actions.onTerms, actions.onPrivacy)
        },
    ) {
        AuthEnter(0) { AuthTitle(stringResource(R.string.gs_login_title), stringResource(R.string.gs_login_sub)) }
        if (state.offline) AuthEnter(1) { BubuNoticeBanner(stringResource(R.string.gs_offline_banner), BubuStatus.Warning, icon = "wifi_off") }
        AuthEnter(2) {
            Column {
                Text(stringResource(R.string.gs_phone), style = BubuType.label.copy(color = BubuColor.Navy))
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(Modifier.width(92.dp).height(58.dp).clip(RoundedCornerShape(29.dp)).background(BubuColor.SurfaceLow).border(1.5.dp, BubuColor.OutlineVariant, RoundedCornerShape(29.dp)), contentAlignment = Alignment.Center) {
                        Text("+213", style = BubuType.mono.copy(fontSize = 16.sp, fontWeight = FontWeight.W700, color = BubuColor.Navy))
                    }
                    BubuTextField(state.phone, actions.onPhone, Modifier.weight(1f), placeholder = "555 123 456", keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone), error = if (state.phoneError) stringResource(R.string.gs_phone_invalid) else null, minHeight = 58.dp)
                }
                Text(stringResource(R.string.gs_otp_note), style = BubuType.bodySm.copy(fontSize = 13.sp, color = BubuColor.TextSecondary), modifier = Modifier.padding(start = 2.dp, top = 10.dp))
                if (state.serverError != null) { Spacer(Modifier.height(8.dp)); BubuInlineError(state.serverError) }
            }
        }
        // Pre-launch testing only: invisible unless the backend reports tester_mode.
        if (state.testerPhone != null) AuthEnter(3) { BubuTextButton(stringResource(R.string.tester_account), actions.onTester, modifier = Modifier.fillMaxWidth()) }
    }
}

// ============================================================================ P09 — registration (light page, Signup artboard)
data class RegisterUiState(
    val name: String = "", val phone: String = "", val email: String = "", val driver: Boolean = false,
    /** Role picker — hidden since the split into two apps (the app decides the role); kept for the legacy snapshot. */
    val showRoleChoice: Boolean = true, val nameError: Boolean = false, val phoneError: Boolean = false,
    val emailError: Boolean = false, val loading: Boolean = false, val serverError: String? = null, val offline: Boolean = false,
    /** Optional self-declared gender (riders only: [showGender] false in the driver app). */
    val gender: String? = null, val showGender: Boolean = false,
)
data class RegisterActions(
    val onName: (String) -> Unit = {}, val onPhone: (String) -> Unit = {}, val onEmail: (String) -> Unit = {}, val onDriver: (Boolean) -> Unit = {},
    val onContinue: () -> Unit = {}, val onLogin: () -> Unit = {}, val onTerms: () -> Unit = {}, val onPrivacy: () -> Unit = {}, val onBack: (() -> Unit)? = null,
    val onGender: (String) -> Unit = {},
)

@Composable
fun RegisterContent(state: RegisterUiState, actions: RegisterActions) {
    NBLightPage(
        actions.onBack, stringResource(R.string.gs_back),
        footer = {
            BubuButton(stringResource(R.string.gs_continue), actions.onContinue, loading = state.loading, enabled = !state.offline, trailingIcon = "arrow_forward", height = 60.dp)
            BubuTextButton(stringResource(R.string.gs_have_account), actions.onLogin, modifier = Modifier.fillMaxWidth())
            TermsFooter(actions.onTerms, actions.onPrivacy)
        },
    ) {
        AuthEnter(0) { AuthTitle(stringResource(R.string.gs_register_title), stringResource(R.string.gs_register_sub), size = 32) }
        if (state.offline) AuthEnter(1) { BubuNoticeBanner(stringResource(R.string.gs_offline_banner), BubuStatus.Warning, icon = "wifi_off") }
        AuthEnter(2) {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                BubuTextField(state.name, actions.onName, label = stringResource(R.string.gs_full_name), placeholder = stringResource(R.string.gs_full_name_hint), error = if (state.nameError) stringResource(R.string.gs_name_invalid) else null, minHeight = 56.dp)
                BubuTextField(state.phone, actions.onPhone, label = stringResource(R.string.gs_phone), placeholder = "555 123 456", keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone), error = if (state.phoneError) stringResource(R.string.gs_phone_invalid) else null, minHeight = 56.dp)
                BubuTextField(state.email, actions.onEmail, label = stringResource(R.string.gs_email_optional), placeholder = "name@example.com", keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email), error = if (state.emailError) stringResource(R.string.gs_email_invalid) else null, minHeight = 56.dp)
                if (state.showGender) GenderPicker(state.gender, actions.onGender)
                if (state.serverError != null) BubuInlineError(state.serverError)
            }
        }
        if (state.showRoleChoice) AuthEnter(3) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.gs_i_am), style = BubuType.section)
                RoleCard("person", stringResource(R.string.gs_role_passenger), stringResource(R.string.gs_role_passenger_body), !state.driver) { actions.onDriver(false) }
                RoleCard("badge", stringResource(R.string.gs_role_driver), stringResource(R.string.gs_role_driver_body), state.driver) { actions.onDriver(true) }
            }
        }
    }
}

@Composable
private fun RoleCard(icon: String, title: String, body: String, selected: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(26.dp)
    Row(
        Modifier.fillMaxWidth().bubuShadow(shape = shape).clip(shape).background(BubuColor.Card).then(if (selected) Modifier.border(2.dp, BubuColor.Blue, shape) else Modifier)
            .pressScale(onClick).padding(14.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        StitchIconBox(icon, size = 46.dp, bg = if (selected) BubuColor.LightBlue else BubuColor.SurfaceLow, fg = if (selected) BubuColor.OnLightBlue else BubuColor.Navy)
        Column(Modifier.weight(1f)) { Text(title, style = BubuType.label.copy(fontSize = 16.sp, fontWeight = FontWeight.W700)); Text(body, style = BubuType.bodySm.copy(fontSize = 13.sp, color = BubuColor.TextSecondary)) }
        BubuIcon(if (selected) "check_circle" else "radio_button_unchecked", size = 24.dp, tint = if (selected) BubuColor.Blue else BubuColor.OutlineVariant, filled = selected)
    }
}

// ============================================================================ P10 — OTP (fully dark; the server code is 4 digits)
data class OtpUiState(val phone: String, val code: String = "", val loading: Boolean = false, val resendSeconds: Int = 0, val serverError: String? = null, val codeError: Boolean = false)
data class OtpActions(val onCode: (String) -> Unit = {}, val onVerify: () -> Unit = {}, val onResend: () -> Unit = {}, val onWrongNumber: () -> Unit = {})

@Composable
fun OtpContent(state: OtpUiState, actions: OtpActions) {
    NBDarkPage(
        actions.onWrongNumber, stringResource(R.string.gs_back),
        footer = {
            BubuButton(stringResource(R.string.gs_verify), actions.onVerify, style = BubuButtonStyle.Accent, loading = state.loading, enabled = BubuValidation.otp(state.code), trailingIcon = "arrow_forward", height = 60.dp)
            Text(
                stringResource(R.string.gs_wrong_number), style = BubuType.labelMd.copy(fontSize = 14.sp, color = BubuColor.BlueSoft),
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).wrapContentHeight(Alignment.CenterVertically).pressScale(actions.onWrongNumber), textAlign = TextAlign.Center
            )
        },
    ) {
        AuthEnter(0) {
            Column {
                Box(Modifier.size(64.dp).clip(RoundedCornerShape(20.dp)).background(NBPanel).border(1.dp, NBPanelLine, RoundedCornerShape(20.dp)), contentAlignment = Alignment.Center) {
                    BubuIcon("lock", size = 30.dp, tint = BubuColor.BlueSoft)
                }
                Text(stringResource(R.string.gs_otp_title), style = BubuType.display.copy(fontSize = 32.sp, lineHeight = 37.sp, fontWeight = FontWeight.W800, color = Color.White), modifier = Modifier.padding(top = 22.dp))
                Text(stringResource(R.string.gs_otp_sub, state.phone), style = BubuType.bodyLg.copy(color = NBMuted), modifier = Modifier.padding(top = 12.dp))
            }
        }
        AuthEnter(1) { NBDarkCodeBoxes(state.code, actions.onCode, error = state.codeError || state.serverError != null) }
        AuthEnter(2) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (state.resendSeconds > 0) {
                            BubuIcon("clock", size = 20.dp, tint = NBMuted)
                            Text(stringResource(R.string.gs_resend_in, state.resendSeconds), style = BubuType.body.copy(fontSize = 15.sp, color = NBMuted))
                        }
                    }
                    Text(
                        stringResource(R.string.gs_resend), style = BubuType.labelMd.copy(fontSize = 14.sp, color = if (state.resendSeconds == 0) BubuColor.BlueSoft else Color(0xFF8FA0C0)),
                        modifier = Modifier.heightIn(min = 48.dp).wrapContentHeight(Alignment.CenterVertically).pressScale({ if (state.resendSeconds == 0) actions.onResend() })
                    )
                }
                when {
                    state.serverError != null -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        BubuIcon("error_circle", size = 16.dp, tint = NBErrorOnDark)
                        Text(state.serverError, style = BubuType.body.copy(color = NBErrorOnDark), modifier = Modifier.weight(1f))
                    }
                    BubuValidation.otp(state.code) -> Text(stringResource(R.string.gs_otp_ready), style = BubuType.body.copy(color = Color(0xFF4ADE80)))
                }
            }
        }
    }
}

// ============================================================================ P11 — profile creation (light page, same anatomy as registration)
data class ProfileSetupUiState(val name: String = "", val email: String = "", val nameError: Boolean = false, val emailError: Boolean = false, val loading: Boolean = false, val serverError: String? = null, val gender: String? = null, val showGender: Boolean = false)
data class ProfileSetupActions(val onName: (String) -> Unit = {}, val onEmail: (String) -> Unit = {}, val onContinue: () -> Unit = {}, val onGender: (String) -> Unit = {})

@Composable
fun ProfileSetupContent(state: ProfileSetupUiState, actions: ProfileSetupActions) {
    NBLightPage(
        null, null,
        footer = { BubuButton(stringResource(R.string.gs_continue), actions.onContinue, loading = state.loading, trailingIcon = "arrow_forward", height = 60.dp) },
    ) {
        AuthEnter(0) { AuthTitle(stringResource(R.string.gs_profile_setup_title), stringResource(R.string.gs_profile_setup_sub), size = 32) }
        AuthEnter(1) {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                BubuTextField(state.name, actions.onName, label = stringResource(R.string.gs_full_name), placeholder = stringResource(R.string.gs_full_name_hint), error = if (state.nameError) stringResource(R.string.gs_name_invalid) else null, minHeight = 56.dp)
                BubuTextField(state.email, actions.onEmail, label = stringResource(R.string.gs_email_optional), placeholder = "name@example.com", keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email), error = if (state.emailError) stringResource(R.string.gs_email_invalid) else null, minHeight = 56.dp)
                if (state.showGender) GenderPicker(state.gender, actions.onGender)
                if (state.serverError != null) BubuInlineError(state.serverError)
            }
        }
    }
}

// ============================================================================ P12 — permissions
data class PermissionsUiState(val locationGranted: Boolean = false, val notificationsGranted: Boolean = false)
data class PermissionsActions(val onLocation: () -> Unit = {}, val onNotifications: () -> Unit = {}, val onContinue: () -> Unit = {})

@Composable
fun PermissionsContent(state: PermissionsUiState, actions: PermissionsActions) {
    NBLightPage(
        null, null,
        footer = { BubuButton(stringResource(if (state.locationGranted) R.string.gs_continue else R.string.gs_not_now), actions.onContinue, style = if (state.locationGranted) BubuButtonStyle.Primary else BubuButtonStyle.Glass, trailingIcon = if (state.locationGranted) "arrow_forward" else null, height = 60.dp) },
    ) {
        AuthEnter(0) { AuthTitle(stringResource(R.string.gs_permissions_title), stringResource(R.string.gs_permissions_sub), size = 32) }
        AuthEnter(1) { PermissionCard("my_location", stringResource(R.string.gs_perm_location), stringResource(R.string.gs_perm_location_body), state.locationGranted, actions.onLocation) }
        AuthEnter(2) { PermissionCard("notifications", stringResource(R.string.gs_perm_notifications), stringResource(R.string.gs_perm_notifications_body), state.notificationsGranted, actions.onNotifications) }
        AuthEnter(3) { Text(stringResource(R.string.gs_perm_note), style = BubuType.bodySm.copy(fontSize = 13.sp, color = BubuColor.TextSecondary), modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp)) }
    }
}

@Composable
private fun PermissionCard(icon: String, title: String, body: String, granted: Boolean, onAllow: () -> Unit) {
    GlassCard(Modifier.fillMaxWidth(), contentPadding = 18.dp) {
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
            StitchIconBox(icon, size = 46.dp)
            Column(Modifier.weight(1f)) { Text(title, style = BubuType.label.copy(fontSize = 16.sp, fontWeight = FontWeight.W700)); Text(body, style = BubuType.bodySm.copy(fontSize = 13.sp, color = BubuColor.TextSecondary)) }
        }
        Spacer(Modifier.height(14.dp))
        if (granted) StatusBadge(stringResource(R.string.gs_allowed), BubuStatus.Success) else BubuButton(stringResource(R.string.gs_allow), onAllow, height = 48.dp)
    }
}

// ============================================================================ P14 — all services
data class AllServicesActions(
    val onBack: () -> Unit = {}, val onRides: () -> Unit = {}, val onFood: () -> Unit = {}, val onGoods: () -> Unit = {}, val onParcels: () -> Unit = {},
    val onOfflineSms: () -> Unit = {}, val onSupport: () -> Unit = {},
    /** BUBU Mesh hub (offline BLE relay); null hides the row. */
    val onMesh: (() -> Unit)? = null,
)

/** [showFood] / [showSms] are false when the server says the capability is off or the SMS gateway is not configured: the entry is removed. */
@Composable
fun AllServicesContent(actions: AllServicesActions, showFood: Boolean = true, showSms: Boolean = true) {
    BubuPage(stringResource(R.string.glass_popular_services), onBack = actions.onBack, backDescription = stringResource(R.string.gs_back), spacing = 16.dp) {
        GlassCard(Modifier.fillMaxWidth(), contentPadding = 14.dp) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                ServiceTile(stringResource(R.string.glass_service_rides), "photo_tile_car", actions.onRides, Modifier.weight(1f))
                if (showFood) ServiceTile(stringResource(R.string.gs_order_food), "photo_tile_scooter", actions.onFood, Modifier.weight(1f))
                ServiceTile(stringResource(R.string.gs_send_goods), "photo_tile_bag", actions.onGoods, Modifier.weight(1f))
                ServiceTile(stringResource(R.string.glass_service_parcels), "photo_tile_parcel", actions.onParcels, Modifier.weight(1f))
            }
        }
        if (showSms) GlassListRow(stringResource(R.string.gp_offline_sms_title), subtitle = stringResource(R.string.gp_offline_sms_sub), icon = "wifi_off", onClick = actions.onOfflineSms, showChevron = true)
        actions.onMesh?.let { GlassListRow(stringResource(R.string.mesh_hub_title), subtitle = stringResource(R.string.mesh_hub_sub_offline), icon = "bluetooth_searching", onClick = it, showChevron = true) }
        GlassListRow(stringResource(R.string.gs_help_support), icon = "support_agent", onClick = actions.onSupport, showChevron = true)
    }
}
