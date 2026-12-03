package dz.kherja.app.ui.screens.auth

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import dz.kherja.app.R
import dz.kherja.app.data.model.UserRole
import dz.kherja.app.ui.navigation.AppState
import dz.kherja.app.ui.navigation.Routes
import dz.kherja.app.ui.theme.BubuCarHeroCard
import dz.kherja.app.ui.theme.BubuOdometerDigit
import dz.kherja.app.ui.theme.KherjaTextButton
import dz.kherja.app.ui.theme.CardBorderGray
import dz.kherja.app.ui.theme.KherjaAvatar
import dz.kherja.app.ui.theme.LightGray
import dz.kherja.app.ui.theme.RoyalBlue
import dz.kherja.app.ui.viewmodel.AuthViewModel
import kotlinx.coroutines.delay
import dz.kherja.app.ui.shared.BubuCard
import dz.kherja.app.ui.shared.BubuFeedbackBanner
import dz.kherja.app.ui.shared.BubuFeedbackKind
import dz.kherja.app.ui.shared.BubuPrimaryButton
import dz.kherja.app.ui.theme.PremiumCardCorner
import dz.kherja.app.ui.theme.SecondaryGray
import dz.kherja.app.ui.theme.premiumPageBackground

/**
 * Auth flow: phone entry → OTP → profile setup (mirrors iOS AuthFlowView).
 * The OTP is a 4-digit code from the server; there is no demo bypass.
 *
 * Layout follows prototype P-09 (Login & OTP Verification): the three
 * steps stack as three white cards on one screen there — phone card,
 * OTP card, profile card — under one header. The native flow keeps its
 * three separate steps (same ViewModel wiring and navigation), so each
 * step renders its own prototype card: the phone card on the start
 * screen (BU badge + car hero above it), the 4-box OTP card, and the
 * profile card with the photo + full-name row and the optional email.
 * Role choice follows prototype W-03: two full-width vertical option
 * cards (Rider / Driver), not side-by-side mini cards.
 */
@Composable
fun AuthFlowScreen(appState: AppState, authVm: AuthViewModel, navController: NavController) {
    val step by authVm.step.collectAsState()
    // New accounts wait here while the location step runs — sign-in only
    // happens after Allow / Not now, so the account is never left
    // half-signed-in if the user backs out of location access.
    var pendingUser by remember { mutableStateOf<dz.kherja.app.data.model.User?>(null) }
    val signInAndGo: (dz.kherja.app.data.model.User) -> Unit = { user ->
        appState.signIn(user)
        navController.navigate(
            if (user.role == UserRole.DRIVER) Routes.DRIVER_ROLE else Routes.PASSENGER_HOME
        ) { popUpTo(Routes.AUTH_PHONE) { inclusive = true } }
    }
    // Register flow (create-account → OTP): the account was just created
    // with the name from the form, so there is no profile setup to do —
    // but the board's "Allow location access" screen still runs before
    // sign-in, like it does for profile-setup accounts.
    val otpSignedIn: (dz.kherja.app.data.model.User) -> Unit = { user ->
        if (authVm.authMode == AuthViewModel.AuthMode.REGISTER) {
            pendingUser = user
            authVm.goToLocationStep()
        } else {
            signInAndGo(user)
        }
    }
    when (step) {
        AuthViewModel.Step.CREATE_ACCOUNT -> CreateAccountScreen(authVm)
        AuthViewModel.Step.PHONE -> PhoneEntryScreen(
            authVm,
            onOpenTerms = { navController.navigate(Routes.TERMS) },
            onOpenPrivacy = { navController.navigate(Routes.PRIVACY) }
        )
        AuthViewModel.Step.OTP -> OtpVerificationScreen(authVm, onSignedIn = otpSignedIn)
        AuthViewModel.Step.PROFILE_SETUP -> ProfileSetupScreen(authVm) { user ->
            pendingUser = user
            authVm.goToLocationStep()
        }
        AuthViewModel.Step.LOCATION_ACCESS -> LocationAccessScreen(
            onDone = { pendingUser?.let(signInAndGo) }
        )
    }
}

/**
 * Board Row 1, last screen: Allow location access — "To find nearby
 * services". Real runtime permission request (fine + coarse). Allow
 * requests it and continues either way (the driver dashboard asks
 * again when going online); Not now skips without blocking sign-in.
 */
@Composable
fun LocationAccessScreen(onDone: () -> Unit) {
    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { onDone() }
    Column(
        modifier = Modifier.fillMaxSize().premiumPageBackground().verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        AuthLogoBadge(sizeDp = 72)
        Column(
            modifier = Modifier.padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .size(96.dp)
                    .background(RoyalBlue.copy(alpha = 0.12f), androidx.compose.foundation.shape.CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.LocationOn,
                    contentDescription = null,
                    tint = RoyalBlue,
                    modifier = Modifier.size(48.dp)
                )
            }
            Text(
                stringResource(R.string.auth_location_title),
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 24.dp, bottom = 8.dp)
            )
            Text(
                stringResource(R.string.auth_location_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = SecondaryGray,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(24.dp))
            BubuPrimaryButton(
                text = stringResource(R.string.auth_location_allow),
                onClick = {
                    launcher.launch(
                        arrayOf(
                            Manifest.permission.ACCESS_FINE_LOCATION,
                            Manifest.permission.ACCESS_COARSE_LOCATION
                        )
                    )
                }
            )
            Spacer(modifier = Modifier.height(8.dp))
            KherjaTextButton(
                text = stringResource(R.string.auth_location_not_now),
                onClick = onDone
            )
        }
    }
}

/**
 * Approved BU monogram badge (v1, user-confirmed 2026-11-30): white
 * interlocked B and U on royal blue. Shown on every auth step; the car
 * hero below it belongs to the start screen only (see PhoneEntryScreen).
 */
@Composable
private fun AuthLogoBadge(sizeDp: Int = 72) {
    Image(
        painter = painterResource(R.drawable.bubu_logo_bu),
        contentDescription = null,
        modifier = Modifier.size(sizeDp.dp).padding(top = 16.dp)
    )
}

/**
 * Board Row 1: "Create your account / Join the BuBu family" — Full name,
 * Phone number, Email (optional), Sign up. Sign up sends a REGISTER-purpose
 * OTP (POST /auth/phone/send-otp, purpose "register") and the existing
 * 4-digit OTP screen + profile completion follow; no new auth API, and no
 * "Continue with Google" button (there is no OAuth client ID — no fake
 * buttons). The role cards stay because verify-otp needs the role up
 * front (Rider by default); returning users reach phone login from the
 * "Log in" link below.
 */
@Composable
internal fun CreateAccountScreen(vm: AuthViewModel) {
    val name by vm.fullName.collectAsState()
    val phone by vm.phone.collectAsState()
    val email by vm.email.collectAsState()
    val error by vm.errorMessage.collectAsState()
    val loading by vm.isLoading.collectAsState()
    var role by remember { mutableStateOf(UserRole.RIDER) }
    Column(
        modifier = Modifier.fillMaxSize().premiumPageBackground().verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        AuthLogoBadge()
        Column(
            modifier = Modifier.padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                stringResource(R.string.auth_create_title),
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )
            Text(
                stringResource(R.string.auth_create_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = SecondaryGray,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 4.dp, bottom = 16.dp)
            )
            BubuCard {
                OutlinedTextField(
                    value = name,
                    onValueChange = vm::setFullName,
                    label = { Text(stringResource(R.string.auth_profile_name)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(12.dp))
                OutlinedTextField(
                    value = phone,
                    onValueChange = vm::setPhone,
                    label = { Text(stringResource(R.string.auth_create_phone)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(12.dp))
                OutlinedTextField(
                    value = email,
                    onValueChange = vm::setEmail,
                    label = { Text(stringResource(R.string.auth_profile_email)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                error?.let {
                    Spacer(modifier = Modifier.height(12.dp))
                    BubuFeedbackBanner(kind = BubuFeedbackKind.Error, message = it)
                }
            }
            Text(
                stringResource(R.string.auth_role),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(top = 20.dp, bottom = 8.dp).fillMaxWidth()
            )
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                RoleOptionCard(
                    label = stringResource(R.string.auth_role_rider),
                    description = stringResource(R.string.auth_role_rider_desc),
                    icon = Icons.Filled.Person,
                    selected = role == UserRole.RIDER,
                    onClick = { role = UserRole.RIDER; vm.setRole(UserRole.RIDER) },
                    modifier = Modifier.fillMaxWidth()
                )
                RoleOptionCard(
                    label = stringResource(R.string.auth_role_driver),
                    description = stringResource(R.string.auth_role_driver_desc),
                    icon = Icons.Filled.DirectionsCar,
                    selected = role == UserRole.DRIVER,
                    onClick = { role = UserRole.DRIVER; vm.setRole(UserRole.DRIVER) },
                    modifier = Modifier.fillMaxWidth()
                )
            }
            Spacer(modifier = Modifier.height(16.dp))
            BubuPrimaryButton(
                text = stringResource(R.string.auth_create_signup),
                onClick = { vm.requestOtp(purpose = "register") {} },
                enabled = name.isNotBlank() && vm.canRequestOtp && !loading
            )
            Spacer(modifier = Modifier.height(8.dp))
            TextButton(onClick = { vm.goToPhoneLogin() }) {
                Text(stringResource(R.string.auth_create_have_account))
            }
        }
    }
}

@Composable
internal fun PhoneEntryScreen(
    vm: AuthViewModel,
    onOpenTerms: () -> Unit = {},
    onOpenPrivacy: () -> Unit = {}
) {
    val phone by vm.phone.collectAsState()
    val error by vm.errorMessage.collectAsState()
    val loading by vm.isLoading.collectAsState()
    var role by remember { mutableStateOf(UserRole.RIDER) }
    Column(
        modifier = Modifier.fillMaxSize().premiumPageBackground().verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Start screen (approved): BU badge over the car hero — the cute
        // blue car on the soft blue sky with the city/palm silhouette.
        AuthLogoBadge()
        // Car hero on the sky background — the approved start-screen look (§9.3).
        BubuCarHeroCard(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp))
        Column(
            modifier = Modifier.padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                stringResource(R.string.auth_phone_prompt),
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(bottom = 16.dp)
            )
            // P-09 phone card: the number field on its own card.
            // Stitch P08 shows the +213 country prefix beside the field;
            // the label already carries it ("+213 5XX XX XX XX") and the
            // note below states the 4-digit SMS code (Stitch says
            // "6-digit" — the real OTP is 4 digits, demo 1234).
            BubuCard {
                OutlinedTextField(
                    value = phone,
                    onValueChange = vm::setPhone,
                    label = { Text("+213 5XX XX XX XX") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    stringResource(R.string.auth_phone_otp_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = SecondaryGray
                )
            }
            error?.let {
                Spacer(modifier = Modifier.height(12.dp))
                BubuFeedbackBanner(kind = BubuFeedbackKind.Error, message = it)
            }
            // Role selection (rider / driver) — W-03: two full-width
            // option cards stacked vertically, selected card outlined in
            // royal blue with a check. The iOS app derives the role from
            // the created profile; Android asks up front so the right
            // flow opens.
            Text(
                stringResource(R.string.auth_role),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(top = 20.dp, bottom = 8.dp).fillMaxWidth()
            )
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                RoleOptionCard(
                    label = stringResource(R.string.auth_role_rider),
                    description = stringResource(R.string.auth_role_rider_desc),
                    icon = Icons.Filled.Person,
                    selected = role == UserRole.RIDER,
                    onClick = { role = UserRole.RIDER; vm.setRole(UserRole.RIDER) },
                    modifier = Modifier.fillMaxWidth()
                )
                RoleOptionCard(
                    label = stringResource(R.string.auth_role_driver),
                    description = stringResource(R.string.auth_role_driver_desc),
                    icon = Icons.Filled.DirectionsCar,
                    selected = role == UserRole.DRIVER,
                    onClick = { role = UserRole.DRIVER; vm.setRole(UserRole.DRIVER) },
                    modifier = Modifier.fillMaxWidth()
                )
            }
            Spacer(modifier = Modifier.height(16.dp))
            BubuPrimaryButton(
                text = stringResource(R.string.auth_phone_send_otp),
                onClick = { vm.requestOtp {} },
                enabled = vm.canRequestOtp && !loading
            )
            Spacer(modifier = Modifier.height(8.dp))
            TextButton(onClick = { vm.goToCreateAccount() }) {
                Text(stringResource(R.string.auth_phone_create_account))
            }
            // Stitch P08: "By continuing, you agree to BUBU's Terms of
            // Service and Privacy Policy." — both links open the real
            // legal screens (outer nav, via AuthFlowScreen).
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp)
            ) {
                Text(
                    stringResource(R.string.auth_agree_prefix),
                    style = MaterialTheme.typography.bodySmall,
                    color = SecondaryGray
                )
                TextButton(
                    onClick = onOpenTerms,
                    contentPadding = PaddingValues(horizontal = 2.dp, vertical = 0.dp)
                ) {
                    Text(
                        stringResource(R.string.legal_terms_title),
                        style = MaterialTheme.typography.bodySmall,
                        color = RoyalBlue
                    )
                }
                Text(
                    stringResource(R.string.auth_agree_and),
                    style = MaterialTheme.typography.bodySmall,
                    color = SecondaryGray
                )
                TextButton(
                    onClick = onOpenPrivacy,
                    contentPadding = PaddingValues(horizontal = 2.dp, vertical = 0.dp)
                ) {
                    Text(
                        stringResource(R.string.legal_privacy_title),
                        style = MaterialTheme.typography.bodySmall,
                        color = RoyalBlue
                    )
                }
            }
        }
    }
}

/**
 * W-03 role option card: leading icon in a light-grey rounded square,
 * title + prototype description line, and a royal-blue check when
 * selected; the whole card is the tap target and the selected card
 * carries the royal-blue outline.
 */
@Composable
private fun RoleOptionCard(
    label: String,
    description: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    BubuCard(
        modifier = modifier.then(
            if (selected) Modifier.border(1.5.dp, RoyalBlue, RoundedCornerShape(PremiumCardCorner))
            else Modifier
        ),
        onClick = onClick
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .background(LightGray, RoundedCornerShape(10.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (selected) RoyalBlue else SecondaryGray,
                    modifier = Modifier.size(20.dp)
                )
            }
            Column(modifier = Modifier.weight(1f).padding(start = 12.dp)) {
                Text(
                    label,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (selected) RoyalBlue else Color.Unspecified,
                    style = MaterialTheme.typography.titleMedium
                )
                Text(
                    description,
                    style = MaterialTheme.typography.bodySmall,
                    color = SecondaryGray
                )
            }
            if (selected) {
                Icon(
                    imageVector = Icons.Filled.Check,
                    contentDescription = null,
                    tint = RoyalBlue,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

/**
 * P-09 OTP card: four individual digit boxes (one per digit of the
 * 4-digit code) driven by a single invisible text field, so the
 * keyboard, the ViewModel wiring (vm.otpCode / vm.setOtpCode) and the
 * 4-digit rule stay exactly as before. Tapping any box focuses the
 * field. A filled box tints royal blue; empty boxes stay light grey.
 */
@Composable
private fun OtpBoxes(otp: String, onOtpChange: (String) -> Unit, label: String) {
    val focusRequester = remember { FocusRequester() }
    BasicTextField(
        value = otp,
        onValueChange = onOtpChange,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        singleLine = true,
        cursorBrush = SolidColor(Color.Transparent),
        textStyle = TextStyle(color = Color.Transparent),
        modifier = Modifier
            .fillMaxWidth()
            .focusRequester(focusRequester)
            .semantics { contentDescription = label },
        decorationBox = { innerTextField ->
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { focusRequester.requestFocus() }
            ) {
                for (i in 0 until 4) {
                    val digit = otp.getOrNull(i)?.toString() ?: ""
                    val filled = digit.isNotEmpty()
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(56.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(
                                if (filled) RoyalBlue.copy(alpha = 0.08f) else LightGray
                            )
                            .border(
                                1.5.dp,
                                if (filled) RoyalBlue else CardBorderGray,
                                RoundedCornerShape(12.dp)
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        // Odometer Stepper moment (UI Moments): each digit
                        // rolls vertically when it changes (260 ms).
                        BubuOdometerDigit(digit = digit)
                    }
                }
            }
            // The real text field stays invisible (zero size): it only
            // owns focus and the keyboard; the boxes above show the code.
            Box(modifier = Modifier.size(0.dp)) { innerTextField() }
        }
    )
}

@Composable
internal fun OtpVerificationScreen(vm: AuthViewModel, onSignedIn: (dz.kherja.app.data.model.User) -> Unit) {
    val otp by vm.otpCode.collectAsState()
    val phone by vm.phone.collectAsState()
    val otpLabel = stringResource(R.string.auth_otp_title)
    val error by vm.errorMessage.collectAsState()
    val loading by vm.isLoading.collectAsState()
    var resent by remember { mutableStateOf(false) }
    // Board "Resend 00:30": the resend button is disabled for 30 s after
    // each code is sent, then the countdown restarts on every resend.
    var resendSeconds by remember { mutableIntStateOf(30) }
    var resendCycle by remember { mutableIntStateOf(0) }
    LaunchedEffect(resendCycle) {
        var remaining = 30
        resendSeconds = remaining
        while (remaining > 0) {
            delay(1000)
            remaining--
            resendSeconds = remaining
        }
    }
    Column(
        modifier = Modifier.fillMaxSize().premiumPageBackground().verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // P-09 header: BU badge only — no car hero on the OTP step (the
        // prototype stacks phone, OTP and profile cards on one screen
        // with no hero art between them).
        AuthLogoBadge(sizeDp = 56)
        Column(
            modifier = Modifier.padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                otpLabel,
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(bottom = 16.dp)
            )
            BubuCard {
                // Stitch P10: "Enter 6-Digit Code / Sent via SMS to
                // +213 555 123 456" — the real OTP is 4 digits (demo
                // 1234), so the copy says 4-digit and shows the real
                // phone the code went to.
                Text(
                    stringResource(R.string.auth_otp_enter_4digit, phone),
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(16.dp))
                OtpBoxes(otp = otp, onOtpChange = vm::setOtpCode, label = otpLabel)
                if (otp.length == 4) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        stringResource(R.string.auth_otp_ready),
                        style = MaterialTheme.typography.bodySmall,
                        color = SecondaryGray,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                // AuthService reports OTP failures as sentinels ("auth.otp.invalid" /
                // "auth.otp.expired") so the message is localised here; any other
                // error is shown as returned by the server.
                error?.let {
                    Spacer(modifier = Modifier.height(12.dp))
                    BubuFeedbackBanner(kind = BubuFeedbackKind.Error, message = 
                        when (it) {
                            "auth.otp.invalid" -> stringResource(R.string.auth_otp_invalid)
                            "auth.otp.expired" -> stringResource(R.string.auth_otp_expired)
                            else -> it
                        }
                    )
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
            BubuPrimaryButton(
                text = stringResource(R.string.auth_otp_verify),
                onClick = { vm.verifyOtp(onSignedIn) },
                // The server requires exactly 4 digits; the button stays disabled
                // until the code is complete.
                enabled = otp.length == 4 && !loading
            )
            Spacer(modifier = Modifier.height(8.dp))
            // Resend (POST /auth/phone/send-otp again) + back to phone entry:
            // without these the OTP screen was a dead end when the code expired
            // (410) or the number was mistyped. Prototype P-09 shows them on
            // one line ("Resend in 0:42 · Wrong number?"); there is no
            // countdown state, so both actions sit side by side here.
            Row(
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(
                    onClick = { vm.requestOtp { resent = true; resendCycle++ } },
                    enabled = !loading && resendSeconds == 0
                ) {
                    Text(
                        if (resendSeconds > 0) stringResource(R.string.auth_otp_resend_in, resendSeconds)
                        else stringResource(R.string.auth_otp_resend)
                    )
                }
                TextButton(onClick = { vm.backToPhone() }) {
                    Text(stringResource(R.string.auth_otp_change_number))
                }
            }
            if (resent) {
                Text(
                    stringResource(R.string.auth_otp_resent),
                    color = SecondaryGray,
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
    }
}

@Composable
internal fun ProfileSetupScreen(vm: AuthViewModel, onSignedIn: (dz.kherja.app.data.model.User) -> Unit) {
    val name by vm.fullName.collectAsState()
    val email by vm.email.collectAsState()
    val error by vm.errorMessage.collectAsState()
    val loading by vm.isLoading.collectAsState()
    Column(
        modifier = Modifier.fillMaxSize().premiumPageBackground().verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // P-09 header: BU badge only, as on the OTP step.
        AuthLogoBadge(sizeDp = 56)
        Column(
            modifier = Modifier.padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                stringResource(R.string.auth_profile_prompt),
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(bottom = 16.dp)
            )
            // P-09 profile card: photo + full-name row — the avatar shows
            // the typed name's initials and updates as the user types.
            // Board Row 1 signup form: Full name, Phone number,
            // Email (optional) — the phone was entered on the first step,
            // so the email field sits here, under the name.
            BubuCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    KherjaAvatar(name)
                    OutlinedTextField(
                        value = name,
                        onValueChange = vm::setFullName,
                        label = { Text(stringResource(R.string.auth_profile_name)) },
                        modifier = Modifier.weight(1f).padding(start = 12.dp)
                    )
                }
                Spacer(modifier = Modifier.height(12.dp))
                OutlinedTextField(
                    value = email,
                    onValueChange = vm::setEmail,
                    label = { Text(stringResource(R.string.auth_profile_email)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                error?.let {
                    Spacer(modifier = Modifier.height(12.dp))
                    BubuFeedbackBanner(kind = BubuFeedbackKind.Error, message = it)
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
            BubuPrimaryButton(
                text = stringResource(R.string.auth_profile_continue),
                onClick = { vm.completeProfile(onSignedIn) },
                enabled = name.isNotBlank() && !loading
            )
        }
    }
}
