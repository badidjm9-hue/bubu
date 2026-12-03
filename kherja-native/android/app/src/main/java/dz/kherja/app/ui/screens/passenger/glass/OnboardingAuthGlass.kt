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

@Composable
private fun BubuLogo(size: androidx.compose.ui.unit.Dp = 120.dp, modifier: Modifier = Modifier) {
    Image(painterResource(R.drawable.bubu_logo), contentDescription = "BUBU", modifier = modifier.size(size), contentScale = ContentScale.Fit)
}

// ============================================================================ P01 — splash
@Composable
fun SplashContent() {
    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFFE6EBFD), Color(0xFFF7F8FC))))) {
        BubuIllustration("photo_splash_city", Modifier.fillMaxSize(), ContentScale.Crop)
        Column(Modifier.fillMaxSize().statusBarsPadding().padding(top = 96.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            BubuLogo(150.dp)
            Text(stringResource(R.string.gs_tagline), style = BubuType.label.copy(color = BubuColor.Navy))
        }
        Box(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 40.dp)) { BubuSpinner(size = 30.dp) }
    }
}

// ============================================================================ P02 — welcome animation
@Composable
fun WelcomeAnimationContent(progress: Float? = null) {
    val t = rememberInfiniteTransition(label = "welcome")
    val anim by t.animateFloat(0f, 1f, infiniteRepeatable(tween(1800, easing = LinearEasing), RepeatMode.Reverse), label = "p")
    val p = progress ?: anim
    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFFE6EBFD), Color(0xFFF7F8FC))))) {
        BubuIllustration("photo_splash_city", Modifier.fillMaxSize().scale(1f + 0.06f * p), ContentScale.Crop)
        Column(Modifier.fillMaxSize().statusBarsPadding().padding(top = 96.dp).alpha(0.4f + 0.6f * p), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(stringResource(R.string.gs_welcome_to), style = BubuType.heading.copy(color = BubuColor.Navy))
            BubuLogo(130.dp)
        }
    }
}

// ============================================================================ P03 — welcome introduction
data class IntroActions(val onGetStarted: () -> Unit = {}, val onSignIn: () -> Unit = {})

@Composable
fun IntroContent(actions: IntroActions) {
    StitchPage(
        footer = {
            BubuButton(stringResource(R.string.gs_get_started), actions.onGetStarted, trailingIcon = "arrow_forward")
            BubuButton(stringResource(R.string.gs_have_account), actions.onSignIn, style = BubuButtonStyle.Glass)
        },
        header = { Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) { BubuLogo(72.dp) } },
    ) {
        BubuIllustration("photo_car_road", Modifier.fillMaxWidth().height(224.dp).clip(RoundedCornerShape(BubuRadius.Sheet)), ContentScale.Crop)
        Column(Modifier.fillMaxWidth().padding(horizontal = 8.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(stringResource(R.string.gs_intro_title), style = BubuType.display, textAlign = TextAlign.Center)
            Text(stringResource(R.string.gs_intro_body), style = BubuType.body.copy(color = BubuColor.TextSecondary), textAlign = TextAlign.Center)
        }
    }
}

// ============================================================================ P04–P06 — onboarding pages (Stitch p05 / p06)
data class OnboardingUiState(val page: Int = 0)
data class OnboardingActions(val onNext: () -> Unit = {}, val onSkip: () -> Unit = {}, val onPage: (Int) -> Unit = {})

private data class OnbChip(val icon: String, val label: Int, val burgundy: Boolean)
private data class OnbPage(val art: String, val badge: String, val badgeBurgundy: Boolean, val chips: List<OnbChip>, val title: Int, val body: Int)
private val onbPages = listOf(
    OnbPage("photo_car_road", "directions_car", false, listOf(OnbChip("sell", R.string.gs_onb1_chip1, false), OnbChip("group", R.string.gs_onb1_chip2, false)), R.string.gs_onb1_title, R.string.gs_onb1_body),
    OnbPage("photo_courier_panel", "two_wheeler", true, listOf(OnbChip("restaurant", R.string.gs_onb2_chip1, true), OnbChip("local_shipping", R.string.gs_onb2_chip2, false)), R.string.gs_onb2_title, R.string.gs_onb2_body),
    OnbPage("photo_parcel_panel", "inventory_2", true, listOf(OnbChip("pin", R.string.gs_onb3_chip1, false), OnbChip("verified_user", R.string.gs_onb3_chip2, true)), R.string.gs_onb3_title, R.string.gs_onb3_body),
)
const val ONBOARDING_PAGES = 3

@Composable
fun OnboardingContent(state: OnboardingUiState, actions: OnboardingActions) {
    val pg = onbPages[state.page.coerceIn(0, 2)]
    val accent = if (pg.badgeBurgundy) BubuColor.Burgundy else BubuColor.Blue
    StitchPage(
        modifier = Modifier.pointerInput(state.page) {
            var dx = 0f
            detectHorizontalDragGestures(onDragStart = { dx = 0f }, onDragEnd = { if (dx < -80) actions.onPage((state.page + 1).coerceAtMost(2)) else if (dx > 80) actions.onPage((state.page - 1).coerceAtLeast(0)) }) { _, d -> dx += d }
        },
        topPad = 24.dp, bottomPad = 40.dp, gap = 32.dp,
        header = {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Text("BUBU", style = BubuType.labelMd.copy(color = BubuColor.Blue))
                Box(Modifier.pressScale(actions.onSkip).clip(RoundedCornerShape(BubuRadius.Pill)).background(Color.White.copy(alpha = 0.85f)).border(1.dp, Color.White, RoundedCornerShape(BubuRadius.Pill)).padding(horizontal = 16.dp, vertical = 6.dp)) {
                    Text(stringResource(R.string.gs_skip), style = BubuType.labelMd.copy(color = BubuColor.TextSecondary))
                }
            }
        },
        footer = { BubuButton(stringResource(if (state.page == 2) R.string.gs_get_started else R.string.gs_next), actions.onNext, trailingIcon = "arrow_forward") },
    ) {
        Box(Modifier.fillMaxWidth().padding(top = 16.dp)) {
            GlassCard(Modifier.fillMaxWidth(), contentPadding = 16.dp) {
                BubuIllustration(pg.art, Modifier.fillMaxWidth().padding(top = 8.dp).height(224.dp).clip(RoundedCornerShape(BubuRadius.Lg)), ContentScale.Crop)
                Spacer(Modifier.height(16.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    pg.chips.forEach { c ->
                        val fg = if (c.burgundy) BubuColor.OnLightBurgundy else BubuColor.OnLightBlue
                        Row(
                            Modifier.weight(1f).clip(RoundedCornerShape(BubuRadius.Md)).background(if (c.burgundy) BubuColor.LightBurgundy.copy(alpha = 0.7f) else BubuColor.LightBlue.copy(alpha = 0.6f)).padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) { BubuIcon(c.icon, size = 18.dp, tint = fg); Text(stringResource(c.label), style = BubuType.labelMd.copy(color = fg), maxLines = 1) }
                    }
                }
            }
            Box(
                Modifier.align(Alignment.TopCenter).offset(y = (-16).dp).size(44.dp)
                    .bubuShadow(y = 8.dp, blur = 20.dp, shape = CircleShape, color = accent, alpha = 0.4f).clip(CircleShape).background(accent),
                contentAlignment = Alignment.Center
            ) { BubuIcon(pg.badge, size = 22.dp, tint = Color.White, filled = true) }
        }
        Column(Modifier.fillMaxWidth().padding(horizontal = 8.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(stringResource(pg.title), style = BubuType.display, textAlign = TextAlign.Center)
            Text(stringResource(pg.body), style = BubuType.body.copy(color = BubuColor.TextSecondary), textAlign = TextAlign.Center)
            Spacer(Modifier.height(2.dp))
            BubuPageDots(ONBOARDING_PAGES, state.page)
        }
    }
}

// ============================================================================ P07 — language selection (Stitch p07)
data class OnbLangOption(val code: String, val badge: String, val name: String, val direction: String)
data class OnbLangState(val options: List<OnbLangOption>, val selected: String)
data class OnbLangActions(val onSelect: (String) -> Unit = {}, val onContinue: () -> Unit = {})

@Composable
fun OnbLanguageContent(state: OnbLangState, actions: OnbLangActions) {
    StitchPage(
        topPad = 32.dp, bottomPad = 40.dp,
        header = {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(Modifier.size(36.dp).bubuShadow(y = 8.dp, blur = 20.dp, shape = RoundedCornerShape(BubuRadius.Md), color = BubuColor.Blue, alpha = 0.4f).clip(RoundedCornerShape(BubuRadius.Md)).background(BubuColor.Blue), contentAlignment = Alignment.Center) {
                        Text("B", style = BubuType.section.copy(color = Color.White))
                    }
                    Text("BUBU", style = BubuType.label)
                }
                Box(Modifier.size(36.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.85f)).border(1.dp, Color.White, CircleShape), contentAlignment = Alignment.Center) {
                    BubuIcon("translate", size = 20.dp, tint = BubuColor.Blue)
                }
            }
        },
        footer = { BubuButton(stringResource(R.string.gs_continue), actions.onContinue, trailingIcon = "arrow_forward") },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.gs_language_title), style = BubuType.display)
            Text(stringResource(R.string.gs_language_sub), style = BubuType.body.copy(color = BubuColor.TextSecondary))
        }
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            state.options.forEach { o ->
                val sel = o.code == state.selected
                val shape = RoundedCornerShape(BubuRadius.Card)
                Row(
                    Modifier.fillMaxWidth().bubuShadow(y = if (sel) 12.dp else 8.dp, blur = if (sel) 28.dp else 20.dp, shape = shape, color = if (sel) BubuColor.Blue else BubuColor.ShadowNavy, alpha = if (sel) 0.16f else 0.06f)
                        .clip(shape).background(Color.White.copy(alpha = if (sel) 0.95f else 0.85f)).border(if (sel) 2.dp else 1.dp, if (sel) BubuColor.Blue else Color.White, shape)
                        .pressScale({ actions.onSelect(o.code) }).padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        val (bg, fg) = when {
                            o.code == "ar" -> BubuColor.LightBurgundy to BubuColor.OnLightBurgundy
                            sel -> BubuColor.LightBlue to BubuColor.OnLightBlue
                            else -> BubuColor.SurfaceContainer to BubuColor.Navy
                        }
                        Box(Modifier.size(44.dp).clip(RoundedCornerShape(BubuRadius.Md)).background(bg), contentAlignment = Alignment.Center) { Text(o.badge, style = BubuType.label.copy(color = fg)) }
                        Column { Text(o.name, style = BubuType.label); Text(o.direction, style = BubuType.bodySm.copy(color = BubuColor.TextSecondary)) }
                    }
                    BubuIcon(if (sel) "check_circle" else "radio_button_unchecked", size = 22.dp, tint = if (sel) BubuColor.Blue else BubuColor.OutlineVariant, filled = sel)
                }
            }
        }
    }
}

// ============================================================================ P08 — login (Stitch p08)
data class LoginUiState(val phone: String = "", val phoneError: Boolean = false, val loading: Boolean = false, val serverError: String? = null, val offline: Boolean = false)
data class LoginActions(
    val onPhone: (String) -> Unit = {}, val onContinue: () -> Unit = {}, val onCreateAccount: () -> Unit = {}, val onBack: (() -> Unit)? = null,
    val onTerms: () -> Unit = {}, val onPrivacy: () -> Unit = {},
)

@Composable
fun BubuWordPill() {
    Row(Modifier.clip(RoundedCornerShape(BubuRadius.Pill)).background(Color.White.copy(alpha = 0.9f)).border(1.dp, Color.White, RoundedCornerShape(BubuRadius.Pill)).padding(horizontal = 14.dp, vertical = 4.dp)) {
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
    StitchPage(
        bottomPad = 32.dp,
        header = { StitchHeader(actions.onBack, stringResource(R.string.gs_back), center = { BubuWordPill() }) },
        footer = {
            BubuButton(stringResource(R.string.gs_continue), actions.onContinue, loading = state.loading, enabled = !state.offline, trailingIcon = "arrow_forward")
            BubuTextButton(stringResource(R.string.gs_no_account), actions.onCreateAccount, modifier = Modifier.fillMaxWidth())
            TermsFooter(actions.onTerms, actions.onPrivacy)
        },
    ) {
        Column {
            Text(stringResource(R.string.gs_login_title), style = BubuType.title)
            Text(stringResource(R.string.gs_login_sub), style = BubuType.body.copy(color = BubuColor.TextSecondary), modifier = Modifier.padding(top = 4.dp))
        }
        if (state.offline) BubuNoticeBanner(stringResource(R.string.gs_offline_banner), BubuStatus.Warning, icon = "wifi_off")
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
}

// ============================================================================ P09 — registration (same anatomy as login)
data class RegisterUiState(
    val name: String = "", val phone: String = "", val email: String = "", val driver: Boolean = false, val nameError: Boolean = false, val phoneError: Boolean = false,
    val emailError: Boolean = false, val loading: Boolean = false, val serverError: String? = null, val offline: Boolean = false,
)
data class RegisterActions(
    val onName: (String) -> Unit = {}, val onPhone: (String) -> Unit = {}, val onEmail: (String) -> Unit = {}, val onDriver: (Boolean) -> Unit = {},
    val onContinue: () -> Unit = {}, val onLogin: () -> Unit = {}, val onTerms: () -> Unit = {}, val onPrivacy: () -> Unit = {}, val onBack: (() -> Unit)? = null,
)

@Composable
fun RegisterContent(state: RegisterUiState, actions: RegisterActions) {
    StitchPage(
        centered = false, gap = 16.dp,
        header = { StitchHeader(actions.onBack, stringResource(R.string.gs_back), center = { BubuWordPill() }) },
        footer = {
            BubuButton(stringResource(R.string.gs_continue), actions.onContinue, loading = state.loading, enabled = !state.offline, trailingIcon = "arrow_forward")
            BubuTextButton(stringResource(R.string.gs_have_account), actions.onLogin, modifier = Modifier.fillMaxWidth())
            TermsFooter(actions.onTerms, actions.onPrivacy)
        },
    ) {
        Column {
            Text(stringResource(R.string.gs_register_title), style = BubuType.title)
            Text(stringResource(R.string.gs_register_sub), style = BubuType.body.copy(color = BubuColor.TextSecondary), modifier = Modifier.padding(top = 4.dp))
        }
        if (state.offline) BubuNoticeBanner(stringResource(R.string.gs_offline_banner), BubuStatus.Warning, icon = "wifi_off")
        GlassCard(Modifier.fillMaxWidth(), contentPadding = 20.dp) {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                BubuTextField(state.name, actions.onName, label = stringResource(R.string.gs_full_name), placeholder = stringResource(R.string.gs_full_name_hint), leadingIcon = "person", error = if (state.nameError) stringResource(R.string.gs_name_invalid) else null)
                BubuTextField(state.phone, actions.onPhone, label = stringResource(R.string.gs_phone), placeholder = "555 123 456", leadingIcon = "call", keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone), error = if (state.phoneError) stringResource(R.string.gs_phone_invalid) else null)
                BubuTextField(state.email, actions.onEmail, label = stringResource(R.string.gs_email_optional), placeholder = "name@example.com", leadingIcon = "info", keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email), error = if (state.emailError) stringResource(R.string.gs_email_invalid) else null)
                if (state.serverError != null) BubuInlineError(state.serverError)
            }
        }
        Text(stringResource(R.string.gs_i_am), style = BubuType.section)
        RoleCard("person", stringResource(R.string.gs_role_passenger), stringResource(R.string.gs_role_passenger_body), !state.driver) { actions.onDriver(false) }
        RoleCard("badge", stringResource(R.string.gs_role_driver), stringResource(R.string.gs_role_driver_body), state.driver) { actions.onDriver(true) }
    }
}

@Composable
private fun RoleCard(icon: String, title: String, body: String, selected: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(BubuRadius.Card)
    Row(
        Modifier.fillMaxWidth().clip(shape).background(Color.White.copy(alpha = if (selected) 0.95f else 0.85f)).border(if (selected) 2.dp else 1.dp, if (selected) BubuColor.Blue else Color.White, shape)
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
    StitchPage(
        header = { StitchHeader(actions.onWrongNumber, stringResource(R.string.gs_back), title = stringResource(R.string.gs_otp_header)) },
        footer = { BubuButton(stringResource(R.string.gs_verify), actions.onVerify, loading = state.loading, enabled = BubuValidation.otp(state.code)) },
    ) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(stringResource(R.string.gs_otp_title), style = BubuType.heading)
            Text(stringResource(R.string.gs_otp_sub, state.phone), style = BubuType.body.copy(color = BubuColor.TextSecondary), modifier = Modifier.padding(top = 4.dp), textAlign = TextAlign.Center)
        }
        GlassCard(Modifier.fillMaxWidth(), contentPadding = 20.dp) {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
                BubuCodeBoxes(state.code, actions.onCode, error = state.codeError || state.serverError != null)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text(if (state.resendSeconds > 0) stringResource(R.string.gs_resend_in, state.resendSeconds) else "", style = BubuType.bodySm.copy(color = BubuColor.TextSecondary))
                    Text(
                        stringResource(R.string.gs_resend), style = BubuType.labelMd.copy(color = if (state.resendSeconds == 0) BubuColor.Blue else BubuColor.TextTertiary),
                        modifier = Modifier.pressScale({ if (state.resendSeconds == 0) actions.onResend() })
                    )
                }
                when {
                    state.serverError != null -> BubuInlineError(state.serverError)
                    BubuValidation.otp(state.code) -> Text(stringResource(R.string.gs_otp_ready), style = BubuType.bodySm.copy(color = BubuColor.Success))
                }
            }
        }
        Text(stringResource(R.string.gs_wrong_number), style = BubuType.labelMd.copy(color = BubuColor.Blue), modifier = Modifier.fillMaxWidth().pressScale(actions.onWrongNumber), textAlign = TextAlign.Center)
    }
}

// ============================================================================ P11 — profile creation
data class ProfileSetupUiState(val name: String = "", val email: String = "", val nameError: Boolean = false, val emailError: Boolean = false, val loading: Boolean = false, val serverError: String? = null)
data class ProfileSetupActions(val onName: (String) -> Unit = {}, val onEmail: (String) -> Unit = {}, val onContinue: () -> Unit = {})

@Composable
fun ProfileSetupContent(state: ProfileSetupUiState, actions: ProfileSetupActions) {
    StitchPage(
        header = { StitchHeader(null, title = stringResource(R.string.gs_profile_setup_title)) },
        footer = { BubuButton(stringResource(R.string.gs_continue), actions.onContinue, loading = state.loading, trailingIcon = "arrow_forward") },
    ) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            BubuAvatar(state.name.ifBlank { "B" }, size = 96.dp)
            Text(stringResource(R.string.gs_profile_setup_sub), style = BubuType.body.copy(color = BubuColor.TextSecondary), textAlign = TextAlign.Center)
        }
        GlassCard(Modifier.fillMaxWidth(), contentPadding = 20.dp) {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                BubuTextField(state.name, actions.onName, label = stringResource(R.string.gs_full_name), placeholder = stringResource(R.string.gs_full_name_hint), leadingIcon = "person", error = if (state.nameError) stringResource(R.string.gs_name_invalid) else null)
                BubuTextField(state.email, actions.onEmail, label = stringResource(R.string.gs_email_optional), placeholder = "name@example.com", leadingIcon = "info", error = if (state.emailError) stringResource(R.string.gs_email_invalid) else null)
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
    val onOfflineSms: () -> Unit = {}, val onBusiness: () -> Unit = {}, val onSupport: () -> Unit = {},
)

@Composable
fun AllServicesContent(actions: AllServicesActions, showBusinessSheet: Boolean = false, onDismissBusiness: () -> Unit = {}) {
    StitchPage(
        centered = false, gap = 16.dp,
        header = { StitchHeader(actions.onBack, stringResource(R.string.gs_back), title = stringResource(R.string.glass_popular_services)) },
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            ServiceTile(stringResource(R.string.glass_service_rides), "photo_tile_car", actions.onRides, Modifier.weight(1f))
            ServiceTile(stringResource(R.string.gs_order_food), "photo_tile_scooter", actions.onFood, Modifier.weight(1f))
            ServiceTile(stringResource(R.string.gs_send_goods), "photo_tile_bag", actions.onGoods, Modifier.weight(1f))
            ServiceTile(stringResource(R.string.glass_service_parcels), "photo_tile_parcel", actions.onParcels, Modifier.weight(1f))
        }
        GlassListRow(stringResource(R.string.gp_offline_sms_title), subtitle = stringResource(R.string.gp_offline_sms_sub), icon = "wifi_off", onClick = actions.onOfflineSms, showChevron = true)
        GlassListRow(stringResource(R.string.glass_service_business), subtitle = stringResource(R.string.gs_business_sub), icon = "work", onClick = actions.onBusiness, showChevron = true)
        GlassListRow(stringResource(R.string.gs_help_support), icon = "support_agent", onClick = actions.onSupport, showChevron = true)
    }
    if (showBusinessSheet) BubuBottomSheet(onDismissBusiness) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            StitchIconBox("work", size = 72.dp, round = true)
            Text(stringResource(R.string.gs_business_soon_title), style = BubuType.heading, textAlign = TextAlign.Center)
            Text(stringResource(R.string.gs_business_soon_body), style = BubuType.body.copy(color = BubuColor.TextSecondary), textAlign = TextAlign.Center)
            BubuButton(stringResource(R.string.gs_got_it), onDismissBusiness)
        }
    }
}
