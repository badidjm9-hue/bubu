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
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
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
import dz.kherja.app.R
import dz.kherja.app.ui.glass.*
import dz.kherja.app.ui.glass.Text

@Composable
private fun BubuLogo(size: androidx.compose.ui.unit.Dp = 120.dp, modifier: Modifier = Modifier) {
    Image(painterResource(R.drawable.bubu_logo), contentDescription = "BUBU", modifier = modifier.size(size), contentScale = ContentScale.Fit)
}

// ============================================================================ P01 — splash (reference phone 1: logo over skyline + car, loader at the bottom)
@Composable
fun SplashContent() {
    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFFE6EBFD), Color(0xFFF7F8FC))))) {
        BubuIllustration("photo_splash_city", Modifier.fillMaxSize(), ContentScale.Crop)
        Column(Modifier.fillMaxSize().statusBarsPadding().padding(top = 96.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            BubuLogo(150.dp)
            Text(stringResource(R.string.gp_tagline), style = BubuType.label.copy(color = BubuColor.Navy))
        }
        Box(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 40.dp)) { BubuSpinner(size = 30.dp) }
    }
}

// ============================================================================ P02 — welcome animation (car drives in, text fades)
@Composable
fun WelcomeAnimationContent(progress: Float? = null) {
    val t = rememberInfiniteTransition(label = "welcome")
    val anim by t.animateFloat(0f, 1f, infiniteRepeatable(tween(1800, easing = LinearEasing), RepeatMode.Reverse), label = "p")
    val p = progress ?: anim
    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFFE6EBFD), Color(0xFFF7F8FC))))) {
        BubuIllustration("photo_splash_city", Modifier.fillMaxSize().scale(1f + 0.06f * p), ContentScale.Crop)
        Column(Modifier.fillMaxSize().statusBarsPadding().padding(top = 96.dp).alpha(0.4f + 0.6f * p), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(stringResource(R.string.gp_welcome_to), style = BubuType.heading.copy(color = BubuColor.Navy))
            BubuLogo(130.dp)
        }
    }
}

// ============================================================================ P03 — welcome introduction (Get started / Sign in)
data class IntroActions(val onGetStarted: () -> Unit = {}, val onSignIn: () -> Unit = {})

@Composable
fun IntroContent(actions: IntroActions) {
    BubuBackground {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = BubuSpace.Screen, vertical = 20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) { BubuLogo(96.dp) }
            BubuIllustration("photo_car_road", Modifier.fillMaxWidth().aspectRatio(912f / 356f).clip(RoundedCornerShape(BubuRadius.Sheet)), ContentScale.Crop)
            Spacer(Modifier.weight(1f))
            Text(stringResource(R.string.gp_intro_title), style = BubuType.title, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
            Text(stringResource(R.string.gp_intro_body), style = BubuType.body, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(8.dp))
            BubuButton(stringResource(R.string.gp_get_started), actions.onGetStarted, trailingIcon = "chevron_right")
            BubuButton(stringResource(R.string.gp_have_account), actions.onSignIn, style = BubuButtonStyle.Glass)
        }
    }
}

// ============================================================================ P04–P06 — onboarding pages (swipe or Next)
data class OnboardingUiState(val page: Int = 0)
data class OnboardingActions(val onNext: () -> Unit = {}, val onSkip: () -> Unit = {}, val onPage: (Int) -> Unit = {})

private data class OnbPage(val art: String, val title: Int, val body: Int)
private val onbPages = listOf(
    OnbPage("photo_car_road", R.string.gp_onb1_title, R.string.gp_onb1_body),
    OnbPage("photo_courier_panel", R.string.gp_onb2_title, R.string.gp_onb2_body),
    OnbPage("photo_trolley_panel", R.string.gp_onb3_title, R.string.gp_onb3_body),
)
const val ONBOARDING_PAGES = 3

@Composable
fun OnboardingContent(state: OnboardingUiState, actions: OnboardingActions) {
    val pg = onbPages[state.page.coerceIn(0, 2)]
    BubuBackground {
        Column(
            Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = BubuSpace.Screen, vertical = 16.dp)
                .pointerInput(state.page) {
                    var dx = 0f
                    detectHorizontalDragGestures(onDragStart = { dx = 0f }, onDragEnd = { if (dx < -80) actions.onPage((state.page + 1).coerceAtMost(2)) else if (dx > 80) actions.onPage((state.page - 1).coerceAtLeast(0)) }) { _, d -> dx += d }
                },
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                BubuLogo(48.dp); Spacer(Modifier.weight(1f)); BubuTextButton(stringResource(R.string.gp_skip), actions.onSkip)
            }
            BubuIllustration(pg.art, Modifier.fillMaxWidth().weight(1f).clip(RoundedCornerShape(BubuRadius.Sheet)), ContentScale.Crop)
            Text(stringResource(pg.title), style = BubuType.title, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
            Text(stringResource(pg.body), style = BubuType.body, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) { BubuPageDots(3, state.page) }
            BubuButton(stringResource(if (state.page == 2) R.string.gp_get_started else R.string.gp_next), actions.onNext, trailingIcon = "chevron_right")
        }
    }
}

// ============================================================================ P08 — login (phone)
data class LoginUiState(val phone: String = "", val phoneError: Boolean = false, val loading: Boolean = false, val serverError: String? = null, val offline: Boolean = false)
data class LoginActions(val onPhone: (String) -> Unit = {}, val onContinue: () -> Unit = {}, val onCreateAccount: () -> Unit = {}, val onBack: (() -> Unit)? = null)

@Composable
fun LoginContent(state: LoginUiState, actions: LoginActions) {
    BubuPage(stringResource(R.string.gp_login_title), onBack = actions.onBack, backDescription = stringResource(R.string.gp_back), subtitle = stringResource(R.string.gp_login_sub),
        footer = {
            BubuButton(stringResource(R.string.gp_send_code), actions.onContinue, loading = state.loading, enabled = !state.offline, trailingIcon = "chevron_right")
            BubuTextButton(stringResource(R.string.gp_no_account), actions.onCreateAccount, modifier = Modifier.fillMaxWidth())
        }) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) { BubuLogo(96.dp) }
        OfflineStrip(state.offline)
        BubuTextField(state.phone, actions.onPhone, label = stringResource(R.string.gp_phone), placeholder = "05 55 00 00 00", leadingIcon = "phone",
            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = KeyboardType.Phone), error = if (state.phoneError) stringResource(R.string.gp_phone_invalid) else null)
        if (state.serverError != null) BubuInlineError(state.serverError)
        Text(stringResource(R.string.gp_otp_note), style = BubuType.caption)
    }
}

// ============================================================================ P09 — registration
data class RegisterUiState(
    val name: String = "", val phone: String = "", val email: String = "", val driver: Boolean = false, val nameError: Boolean = false, val phoneError: Boolean = false,
    val emailError: Boolean = false, val loading: Boolean = false, val serverError: String? = null, val offline: Boolean = false,
)
data class RegisterActions(
    val onName: (String) -> Unit = {}, val onPhone: (String) -> Unit = {}, val onEmail: (String) -> Unit = {}, val onDriver: (Boolean) -> Unit = {},
    val onContinue: () -> Unit = {}, val onLogin: () -> Unit = {}, val onTerms: () -> Unit = {}, val onBack: (() -> Unit)? = null,
)

@Composable
fun RegisterContent(state: RegisterUiState, actions: RegisterActions) {
    BubuPage(stringResource(R.string.gp_register_title), onBack = actions.onBack, backDescription = stringResource(R.string.gp_back), subtitle = stringResource(R.string.gp_register_sub),
        footer = {
            BubuButton(stringResource(R.string.gp_send_code), actions.onContinue, loading = state.loading, enabled = !state.offline, trailingIcon = "chevron_right")
            BubuTextButton(stringResource(R.string.gp_have_account), actions.onLogin, modifier = Modifier.fillMaxWidth())
        }) {
        OfflineStrip(state.offline)
        BubuTextField(state.name, actions.onName, label = stringResource(R.string.gp_full_name), placeholder = stringResource(R.string.gp_full_name_hint), leadingIcon = "profile", error = if (state.nameError) stringResource(R.string.gp_name_invalid) else null)
        BubuTextField(state.phone, actions.onPhone, label = stringResource(R.string.gp_phone), placeholder = "05 55 00 00 00", leadingIcon = "phone",
            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = KeyboardType.Phone), error = if (state.phoneError) stringResource(R.string.gp_phone_invalid) else null)
        BubuTextField(state.email, actions.onEmail, label = stringResource(R.string.gp_email_optional), placeholder = "name@example.com", leadingIcon = "info", error = if (state.emailError) stringResource(R.string.gp_email_invalid) else null)
        SectionHeader(stringResource(R.string.gp_i_am))
        GlassOptionCard(selected = !state.driver, onClick = { actions.onDriver(false) }) { Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) { BubuIcon("passenger", size = 28.dp); Text(stringResource(R.string.gp_role_passenger), style = BubuType.label) } }
        GlassOptionCard(selected = state.driver, onClick = { actions.onDriver(true) }) { Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) { BubuIcon("driver", size = 28.dp); Text(stringResource(R.string.gp_role_driver), style = BubuType.label) } }
        if (state.serverError != null) BubuInlineError(state.serverError)
        BubuTextButton(stringResource(R.string.gp_terms_agree), actions.onTerms, modifier = Modifier.fillMaxWidth())
    }
}

// ============================================================================ P10 — OTP
data class OtpUiState(val phone: String, val code: String = "", val loading: Boolean = false, val resendSeconds: Int = 0, val serverError: String? = null, val codeError: Boolean = false)
data class OtpActions(val onCode: (String) -> Unit = {}, val onVerify: () -> Unit = {}, val onResend: () -> Unit = {}, val onWrongNumber: () -> Unit = {})

@Composable
fun OtpContent(state: OtpUiState, actions: OtpActions) {
    BubuPage(stringResource(R.string.gp_otp_title), onBack = actions.onWrongNumber, backDescription = stringResource(R.string.gp_back), subtitle = stringResource(R.string.gp_otp_sub, state.phone),
        footer = {
            BubuButton(stringResource(R.string.gp_verify), actions.onVerify, loading = state.loading, enabled = BubuValidation.otp(state.code))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                BubuTextButton(if (state.resendSeconds > 0) stringResource(R.string.auth_otp_resend_in, state.resendSeconds) else stringResource(R.string.auth_otp_resend), if (state.resendSeconds == 0) actions.onResend else ({}))
                BubuTextButton(stringResource(R.string.gp_wrong_number), actions.onWrongNumber)
            }
        }) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) { GlassIconTile("lock", size = 72.dp) }
        Spacer(Modifier.height(8.dp))
        BubuCodeBoxes(state.code, actions.onCode, error = state.codeError || state.serverError != null)
        if (state.serverError != null) BubuInlineError(state.serverError)
    }
}

// ============================================================================ P11 — profile creation
data class ProfileSetupUiState(val name: String = "", val email: String = "", val nameError: Boolean = false, val emailError: Boolean = false, val loading: Boolean = false, val serverError: String? = null)
data class ProfileSetupActions(val onName: (String) -> Unit = {}, val onEmail: (String) -> Unit = {}, val onContinue: () -> Unit = {})

@Composable
fun ProfileSetupContent(state: ProfileSetupUiState, actions: ProfileSetupActions) {
    BubuPage(stringResource(R.string.gp_profile_setup_title), subtitle = stringResource(R.string.gp_profile_setup_sub),
        footer = { BubuButton(stringResource(R.string.gp_continue), actions.onContinue, loading = state.loading, trailingIcon = "chevron_right") }) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) { BubuAvatar(state.name.ifBlank { "B" }, size = 96.dp) }
        BubuTextField(state.name, actions.onName, label = stringResource(R.string.gp_full_name), placeholder = stringResource(R.string.gp_full_name_hint), leadingIcon = "profile", error = if (state.nameError) stringResource(R.string.gp_name_invalid) else null)
        BubuTextField(state.email, actions.onEmail, label = stringResource(R.string.gp_email_optional), placeholder = "name@example.com", leadingIcon = "info", error = if (state.emailError) stringResource(R.string.gp_email_invalid) else null)
        if (state.serverError != null) BubuInlineError(state.serverError)
    }
}

// ============================================================================ P12 — permissions (location + notifications)
data class PermissionsUiState(val locationGranted: Boolean = false, val notificationsGranted: Boolean = false)
data class PermissionsActions(val onLocation: () -> Unit = {}, val onNotifications: () -> Unit = {}, val onContinue: () -> Unit = {})

@Composable
fun PermissionsContent(state: PermissionsUiState, actions: PermissionsActions) {
    BubuPage(stringResource(R.string.gp_permissions_title), subtitle = stringResource(R.string.gp_permissions_sub),
        footer = {
            BubuButton(stringResource(if (state.locationGranted) R.string.gp_continue else R.string.gp_not_now), actions.onContinue, style = if (state.locationGranted) BubuButtonStyle.Primary else BubuButtonStyle.Glass)
        }) {
        PermissionCard("location_permission", stringResource(R.string.gp_perm_location), stringResource(R.string.gp_perm_location_body), state.locationGranted, actions.onLocation)
        PermissionCard("bell_permission", stringResource(R.string.gp_perm_notifications), stringResource(R.string.gp_perm_notifications_body), state.notificationsGranted, actions.onNotifications)
        Text(stringResource(R.string.gp_perm_note), style = BubuType.caption)
    }
}

@Composable
private fun PermissionCard(icon: String, title: String, body: String, granted: Boolean, onAllow: () -> Unit) {
    GlassCard(Modifier.fillMaxWidth()) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            GlassIconTile(icon, size = 56.dp)
            Column(Modifier.weight(1f)) { Text(title, style = BubuType.section); Text(body, style = BubuType.bodySm) }
        }
        Spacer(Modifier.height(12.dp))
        if (granted) StatusBadge(stringResource(R.string.gp_allowed), BubuStatus.Success) else BubuButton(stringResource(R.string.gp_allow), onAllow, height = 48.dp)
    }
}

// ============================================================================ P14 — all services
data class AllServicesActions(
    val onBack: () -> Unit = {}, val onRides: () -> Unit = {}, val onFood: () -> Unit = {}, val onGoods: () -> Unit = {}, val onParcels: () -> Unit = {},
    val onOfflineSms: () -> Unit = {}, val onBusiness: () -> Unit = {}, val onSupport: () -> Unit = {},
)

@Composable
fun AllServicesContent(actions: AllServicesActions, showBusinessSheet: Boolean = false, onDismissBusiness: () -> Unit = {}) {
    BubuPage(stringResource(R.string.glass_popular_services), onBack = actions.onBack, backDescription = stringResource(R.string.gp_back)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            ServiceTile(stringResource(R.string.glass_service_rides), "photo_tile_car", actions.onRides, Modifier.weight(1f))
            ServiceTile(stringResource(R.string.gp_order_food), "photo_tile_scooter", actions.onFood, Modifier.weight(1f))
            ServiceTile(stringResource(R.string.gp_send_goods), "photo_tile_bag", actions.onGoods, Modifier.weight(1f))
            ServiceTile(stringResource(R.string.glass_service_parcels), "photo_tile_parcel", actions.onParcels, Modifier.weight(1f))
        }
        GlassListRow(stringResource(R.string.gp_offline_sms_title), subtitle = stringResource(R.string.gp_offline_sms_sub), icon = "offline", onClick = actions.onOfflineSms, showChevron = true)
        GlassListRow(stringResource(R.string.glass_service_business), subtitle = stringResource(R.string.gp_business_sub), icon = "business", onClick = actions.onBusiness, showChevron = true)
        GlassListRow(stringResource(R.string.gp_help_support), icon = "support", onClick = actions.onSupport, showChevron = true)
    }
    if (showBusinessSheet) BubuBottomSheet(onDismissBusiness) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            BubuIllustration("business_bag", Modifier.size(120.dp))
            Text(stringResource(R.string.gp_business_soon_title), style = BubuType.heading, textAlign = TextAlign.Center)
            Text(stringResource(R.string.gp_business_soon_body), style = BubuType.body, textAlign = TextAlign.Center)
            BubuButton(stringResource(R.string.gp_got_it), onDismissBusiness)
        }
    }
}
