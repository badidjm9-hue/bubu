@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package dz.kherja.app.ui.screens.passenger.glass

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.graphics.graphicsLayer
import dz.kherja.app.R
import dz.kherja.app.ui.glass.BubuBackground
import dz.kherja.app.ui.glass.BubuBottomSheet
import dz.kherja.app.ui.glass.BubuButton
import dz.kherja.app.ui.glass.BubuButtonStyle
import dz.kherja.app.ui.glass.BubuCodeBoxes
import dz.kherja.app.ui.glass.BubuColor
import dz.kherja.app.ui.glass.BubuIcon
import dz.kherja.app.ui.glass.BubuIllustration
import dz.kherja.app.ui.glass.BubuInlineError
import dz.kherja.app.ui.glass.BubuNoticeBanner
import dz.kherja.app.ui.glass.BubuPageDots
import dz.kherja.app.ui.glass.BubuRadius
import dz.kherja.app.ui.glass.BubuSpinner
import dz.kherja.app.ui.glass.BubuStatus
import dz.kherja.app.ui.glass.BubuTextButton
import dz.kherja.app.ui.glass.BubuTextField
import dz.kherja.app.ui.glass.BubuType
import dz.kherja.app.ui.glass.BubuValidation
import dz.kherja.app.ui.glass.BubuAvatar
import dz.kherja.app.ui.glass.GlassCard
import dz.kherja.app.ui.glass.GlassIconButton
import dz.kherja.app.ui.glass.GlassListRow
import dz.kherja.app.ui.glass.ServiceTile
import dz.kherja.app.ui.glass.StatusBadge
import dz.kherja.app.ui.glass.Text
import dz.kherja.app.ui.glass.bubuShadow
import dz.kherja.app.ui.glass.pressScale
import dz.kherja.app.ui.glass.motion.BubuEnterItem
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.wrapContentHeight

// ============================================================================ P08 — login (Stitch p08)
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
            Text(terms, style = BubuType.bodySm.copy(color = BubuColor.Blue, textDecoration = androidx.compose.ui.text.style.TextDecoration.Underline), modifier = Modifier.pressScale(onTerms))
            Text(privacy, style = BubuType.bodySm.copy(color = BubuColor.Blue, textDecoration = androidx.compose.ui.text.style.TextDecoration.Underline), modifier = Modifier.pressScale(onPrivacy))
        }
    }
}

@Composable
fun LoginContent(state: LoginUiState, actions: LoginActions) {
    AquaAuthPage(
        actions.onBack, stringResource(R.string.gs_back), footerIndex = 4,
        footer = {
            BubuButton(stringResource(R.string.gs_continue), actions.onContinue, loading = state.loading, enabled = !state.offline, trailingIcon = "arrow_forward")
            BubuTextButton(stringResource(R.string.gs_no_account), actions.onCreateAccount, modifier = Modifier.fillMaxWidth())
            TermsFooter(actions.onTerms, actions.onPrivacy)
        },
    ) {
        AuthEnter(0) {
            Column {
                Text(stringResource(R.string.gs_login_title), style = BubuType.title)
                Text(stringResource(R.string.gs_login_sub), style = BubuType.body.copy(color = BubuColor.TextSecondary), modifier = Modifier.padding(top = 4.dp))
            }
        }
        if (state.offline) AuthEnter(1) { BubuNoticeBanner(stringResource(R.string.gs_offline_banner), BubuStatus.Warning, icon = "wifi_off") }
        AuthEnter(2) {
            GlassCard(Modifier.fillMaxWidth(), contentPadding = 20.dp) {
                Text(stringResource(R.string.gs_phone), style = BubuType.labelMd)
                Spacer(Modifier.height(12.dp))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(Modifier.height(52.dp).clip(RoundedCornerShape(BubuRadius.Md)).background(BubuColor.SurfaceLow).border(1.dp, BubuColor.OutlineVariant.copy(alpha = 0.6f), RoundedCornerShape(BubuRadius.Md)).padding(horizontal = 14.dp), contentAlignment = Alignment.Center) {
                        Text("+213", style = BubuType.mono)
                    }
                    BubuTextField(state.phone, actions.onPhone, Modifier.weight(1f), placeholder = "555 123 456", keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone), error = if (state.phoneError) stringResource(R.string.gs_phone_invalid) else null)
                }
                Spacer(Modifier.height(12.dp))
                Text(stringResource(R.string.gs_otp_note), style = BubuType.bodySm.copy(color = BubuColor.TextSecondary))
                if (state.serverError != null) { Spacer(Modifier.height(8.dp)); BubuInlineError(state.serverError) }
            }
        }
        // Pre-launch testing only: invisible unless the backend reports tester_mode.
        if (state.testerPhone != null) AuthEnter(3) { BubuTextButton(stringResource(R.string.tester_account), actions.onTester, modifier = Modifier.fillMaxWidth()) }
    }
}

// ============================================================================ P09 — registration (same anatomy as login)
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
    AquaAuthPage(
        actions.onBack, stringResource(R.string.gs_back), footerIndex = 5,
        footer = {
            BubuButton(stringResource(R.string.gs_continue), actions.onContinue, loading = state.loading, enabled = !state.offline, trailingIcon = "arrow_forward")
            BubuTextButton(stringResource(R.string.gs_have_account), actions.onLogin, modifier = Modifier.fillMaxWidth())
            TermsFooter(actions.onTerms, actions.onPrivacy)
        },
    ) {
        AuthEnter(0) {
            Column {
                Text(stringResource(R.string.gs_register_title), style = BubuType.title)
                Text(stringResource(R.string.gs_register_sub), style = BubuType.body.copy(color = BubuColor.TextSecondary), modifier = Modifier.padding(top = 4.dp))
            }
        }
        if (state.offline) AuthEnter(1) { BubuNoticeBanner(stringResource(R.string.gs_offline_banner), BubuStatus.Warning, icon = "wifi_off") }
        AuthEnter(2) {
            GlassCard(Modifier.fillMaxWidth(), contentPadding = 20.dp) {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    BubuTextField(state.name, actions.onName, label = stringResource(R.string.gs_full_name), placeholder = stringResource(R.string.gs_full_name_hint), leadingIcon = "person", error = if (state.nameError) stringResource(R.string.gs_name_invalid) else null)
                    BubuTextField(state.phone, actions.onPhone, label = stringResource(R.string.gs_phone), placeholder = "555 123 456", leadingIcon = "call", keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone), error = if (state.phoneError) stringResource(R.string.gs_phone_invalid) else null)
                    BubuTextField(state.email, actions.onEmail, label = stringResource(R.string.gs_email_optional), placeholder = "name@example.com", leadingIcon = "info", keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email), error = if (state.emailError) stringResource(R.string.gs_email_invalid) else null)
                    if (state.showGender) GenderPicker(state.gender, actions.onGender)
                    if (state.serverError != null) BubuInlineError(state.serverError)
                }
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
    val shape = RoundedCornerShape(BubuRadius.Card)
    Row(
        Modifier.fillMaxWidth().clip(shape).background(BubuColor.Card.copy(alpha = if (selected) 0.95f else 0.85f)).border(if (selected) 2.dp else 1.dp, if (selected) BubuColor.Blue else Color.White, shape)
            .pressScale(onClick).padding(16.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        StitchIconBox(icon, bg = if (selected) BubuColor.LightBlue else BubuColor.SurfaceContainer, fg = if (selected) BubuColor.OnLightBlue else BubuColor.Navy)
        Column(Modifier.weight(1f)) { Text(title, style = BubuType.label); Text(body, style = BubuType.bodySm.copy(color = BubuColor.TextSecondary)) }
        BubuIcon(if (selected) "check_circle" else "radio_button_unchecked", size = 22.dp, tint = if (selected) BubuColor.Blue else BubuColor.OutlineVariant, filled = selected)
    }
}

// ============================================================================ P10 — OTP (Stitch p10; the server code is 4 digits, Stitch draws 6)
data class OtpUiState(val phone: String, val code: String = "", val loading: Boolean = false, val resendSeconds: Int = 0, val serverError: String? = null, val codeError: Boolean = false)
data class OtpActions(val onCode: (String) -> Unit = {}, val onVerify: () -> Unit = {}, val onResend: () -> Unit = {}, val onWrongNumber: () -> Unit = {})

@Composable
fun OtpContent(state: OtpUiState, actions: OtpActions) {
    AquaAuthPage(
        actions.onWrongNumber, stringResource(R.string.gs_back), footerIndex = 3,
        footer = { BubuButton(stringResource(R.string.gs_verify), actions.onVerify, loading = state.loading, enabled = BubuValidation.otp(state.code)) },
    ) {
        AuthEnter(0) {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(stringResource(R.string.gs_otp_title), style = BubuType.heading)
                Text(stringResource(R.string.gs_otp_sub, state.phone), style = BubuType.body.copy(color = BubuColor.TextSecondary), modifier = Modifier.padding(top = 4.dp), textAlign = TextAlign.Center)
            }
        }
        AuthEnter(1) {
            GlassCard(Modifier.fillMaxWidth(), contentPadding = 20.dp) {
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    BubuCodeBoxes(state.code, actions.onCode, error = state.codeError || state.serverError != null)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(if (state.resendSeconds > 0) stringResource(R.string.gs_resend_in, state.resendSeconds) else "", style = BubuType.bodySm.copy(color = BubuColor.TextSecondary))
                        Text(
                            stringResource(R.string.gs_resend), style = BubuType.labelMd.copy(color = if (state.resendSeconds == 0) BubuColor.Blue else BubuColor.TextTertiary),
                            modifier = Modifier.heightIn(min = 48.dp).wrapContentHeight(Alignment.CenterVertically).pressScale({ if (state.resendSeconds == 0) actions.onResend() })
                        )
                    }
                    when {
                        state.serverError != null -> BubuInlineError(state.serverError)
                        BubuValidation.otp(state.code) -> Text(stringResource(R.string.gs_otp_ready), style = BubuType.bodySm.copy(color = BubuColor.Success))
                    }
                }
            }
        }
        AuthEnter(2) {
            Text(stringResource(R.string.gs_wrong_number), style = BubuType.labelMd.copy(color = BubuColor.Blue), modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).wrapContentHeight(Alignment.CenterVertically).pressScale(actions.onWrongNumber), textAlign = TextAlign.Center)
        }
    }
}

// ============================================================================ P11 — profile creation
data class ProfileSetupUiState(val name: String = "", val email: String = "", val nameError: Boolean = false, val emailError: Boolean = false, val loading: Boolean = false, val serverError: String? = null, val gender: String? = null, val showGender: Boolean = false)
data class ProfileSetupActions(val onName: (String) -> Unit = {}, val onEmail: (String) -> Unit = {}, val onContinue: () -> Unit = {}, val onGender: (String) -> Unit = {})

@Composable
fun ProfileSetupContent(state: ProfileSetupUiState, actions: ProfileSetupActions) {
    AquaAuthPage(
        null, footerIndex = 3,
        footer = { BubuButton(stringResource(R.string.gs_continue), actions.onContinue, loading = state.loading, trailingIcon = "arrow_forward") },
    ) {
        AuthEnter(0) {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(stringResource(R.string.gs_profile_setup_title), style = BubuType.title, textAlign = TextAlign.Center)
                Text(stringResource(R.string.gs_profile_setup_sub), style = BubuType.body.copy(color = BubuColor.TextSecondary), textAlign = TextAlign.Center)
            }
        }
        AuthEnter(1) {
            GlassCard(Modifier.fillMaxWidth(), contentPadding = 20.dp) {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    BubuTextField(state.name, actions.onName, label = stringResource(R.string.gs_full_name), placeholder = stringResource(R.string.gs_full_name_hint), leadingIcon = "person", error = if (state.nameError) stringResource(R.string.gs_name_invalid) else null)
                    BubuTextField(state.email, actions.onEmail, label = stringResource(R.string.gs_email_optional), placeholder = "name@example.com", leadingIcon = "info", error = if (state.emailError) stringResource(R.string.gs_email_invalid) else null)
                    if (state.showGender) GenderPicker(state.gender, actions.onGender)
                    if (state.serverError != null) BubuInlineError(state.serverError)
                }
            }
        }
    }
}

// ============================================================================ P12 — permissions
data class PermissionsUiState(val locationGranted: Boolean = false, val notificationsGranted: Boolean = false)
data class PermissionsActions(val onLocation: () -> Unit = {}, val onNotifications: () -> Unit = {}, val onContinue: () -> Unit = {})

@Composable
fun PermissionsContent(state: PermissionsUiState, actions: PermissionsActions) {
    StitchPage(
        header = { StitchHeader(null, title = stringResource(R.string.gs_permissions_title)) },
        footer = { BubuButton(stringResource(if (state.locationGranted) R.string.gs_continue else R.string.gs_not_now), actions.onContinue, style = if (state.locationGranted) BubuButtonStyle.Primary else BubuButtonStyle.Glass) },
    ) {
        Text(stringResource(R.string.gs_permissions_sub), style = BubuType.body.copy(color = BubuColor.TextSecondary), textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
        PermissionCard("my_location", stringResource(R.string.gs_perm_location), stringResource(R.string.gs_perm_location_body), state.locationGranted, actions.onLocation)
        PermissionCard("notifications", stringResource(R.string.gs_perm_notifications), stringResource(R.string.gs_perm_notifications_body), state.notificationsGranted, actions.onNotifications)
        Text(stringResource(R.string.gs_perm_note), style = BubuType.bodySm.copy(color = BubuColor.TextSecondary), textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
    }
}

@Composable
private fun PermissionCard(icon: String, title: String, body: String, granted: Boolean, onAllow: () -> Unit) {
    GlassCard(Modifier.fillMaxWidth(), contentPadding = 20.dp) {
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
            StitchIconBox(icon, size = 52.dp)
            Column(Modifier.weight(1f)) { Text(title, style = BubuType.section); Text(body, style = BubuType.bodySm.copy(color = BubuColor.TextSecondary)) }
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
    StitchPage(
        centered = false, gap = 16.dp,
        header = { StitchHeader(actions.onBack, stringResource(R.string.gs_back), title = stringResource(R.string.glass_popular_services)) },
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            ServiceTile(stringResource(R.string.glass_service_rides), "photo_tile_car", actions.onRides, Modifier.weight(1f))
            if (showFood) ServiceTile(stringResource(R.string.gs_order_food), "photo_tile_scooter", actions.onFood, Modifier.weight(1f))
            ServiceTile(stringResource(R.string.gs_send_goods), "photo_tile_bag", actions.onGoods, Modifier.weight(1f))
            ServiceTile(stringResource(R.string.glass_service_parcels), "photo_tile_parcel", actions.onParcels, Modifier.weight(1f))
        }
        if (showSms) GlassListRow(stringResource(R.string.gp_offline_sms_title), subtitle = stringResource(R.string.gp_offline_sms_sub), icon = "wifi_off", onClick = actions.onOfflineSms, showChevron = true)
        actions.onMesh?.let { GlassListRow(stringResource(R.string.mesh_hub_title), subtitle = stringResource(R.string.mesh_hub_sub_offline), icon = "bluetooth_searching", onClick = it, showChevron = true) }
        GlassListRow(stringResource(R.string.gs_help_support), icon = "support_agent", onClick = actions.onSupport, showChevron = true)
    }
}
