package dz.kherja.app.ui.screens.auth

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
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
import dz.kherja.app.ui.theme.BubuCarHero
import dz.kherja.app.ui.theme.Burgundy
import dz.kherja.app.ui.theme.KherjaCard
import dz.kherja.app.ui.theme.KherjaPrimaryButton
import dz.kherja.app.ui.theme.RoyalBlue
import dz.kherja.app.ui.theme.screenBackground
import dz.kherja.app.ui.viewmodel.AuthViewModel

/**
 * Auth flow: phone entry → OTP → profile setup (mirrors iOS AuthFlowView).
 * The OTP is a 6-digit code from the server; there is no demo bypass.
 */
@Composable
fun AuthFlowScreen(appState: AppState, authVm: AuthViewModel, navController: NavController) {
    val step by authVm.step.collectAsState()
    when (step) {
        AuthViewModel.Step.PHONE -> PhoneEntryScreen(authVm)
        AuthViewModel.Step.OTP -> OtpVerificationScreen(authVm) { user ->
            appState.signIn(user)
            navController.navigate(
                if (user.role == UserRole.DRIVER) Routes.DRIVER_DASHBOARD else Routes.PASSENGER_HOME
            ) { popUpTo(Routes.AUTH_PHONE) { inclusive = true } }
        }
        AuthViewModel.Step.PROFILE_SETUP -> ProfileSetupScreen(authVm) { user ->
            appState.signIn(user)
            navController.navigate(
                if (user.role == UserRole.DRIVER) Routes.DRIVER_REGISTER else Routes.PASSENGER_HOME
            ) { popUpTo(Routes.AUTH_PHONE) { inclusive = true } }
        }
    }
}

/** Burgundy-tinted error chip (replaces bare red text). */
@Composable
private fun ErrorChip(text: String) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(Burgundy.copy(alpha = 0.12f), RoundedCornerShape(12.dp))
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        Text(text, color = Burgundy, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun PhoneEntryScreen(vm: AuthViewModel) {
    val phone by vm.phone.collectAsState()
    val error by vm.errorMessage.collectAsState()
    val loading by vm.isLoading.collectAsState()
    Column(
        modifier = Modifier.fillMaxSize().screenBackground(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Approved BU monogram logo (v1, user-confirmed 2026-11-30): white
        // interlocked B and U on royal blue, above the car hero (§10).
        Image(
            painter = painterResource(R.drawable.bubu_logo_bu),
            contentDescription = null,
            modifier = Modifier.size(72.dp).padding(top = 16.dp)
        )
        // Car hero on the sky background — the approved start-screen look (§9.3).
        BubuCarHero(modifier = Modifier.fillMaxWidth().height(220.dp))
        Column(
            modifier = Modifier.padding(24.dp).verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
        Text(
            stringResource(R.string.auth_phone_prompt),
            fontSize = 22.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(vertical = 16.dp)
        )
        KherjaCard {
            OutlinedTextField(
                value = phone,
                onValueChange = vm::setPhone,
                label = { Text("+213 5XX XX XX XX") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                modifier = Modifier.fillMaxWidth()
            )
            // Role selection (rider / driver) — the iOS app derives the role from
            // the created profile; Android asks up front so the right flow opens.
            Text(stringResource(R.string.auth_role), modifier = Modifier.padding(top = 16.dp, bottom = 8.dp))
            var role by remember { mutableStateOf(UserRole.RIDER) }
            Row {
                RoleOptionCard(
                    label = stringResource(R.string.auth_role_rider),
                    icon = Icons.Filled.Person,
                    selected = role == UserRole.RIDER,
                    onClick = { role = UserRole.RIDER; vm.setRole(UserRole.RIDER) },
                    modifier = Modifier.weight(1f).padding(end = 4.dp)
                )
                RoleOptionCard(
                    label = stringResource(R.string.auth_role_driver),
                    icon = Icons.Filled.DirectionsCar,
                    selected = role == UserRole.DRIVER,
                    onClick = { role = UserRole.DRIVER; vm.setRole(UserRole.DRIVER) },
                    modifier = Modifier.weight(1f).padding(start = 4.dp)
                )
            }
            error?.let {
                Spacer(modifier = Modifier.height(12.dp))
                ErrorChip(it)
            }
        }
        Spacer(modifier = Modifier.height(16.dp))
        KherjaPrimaryButton(
            text = stringResource(R.string.auth_phone_send_otp),
            onClick = { vm.requestOtp {} },
            enabled = vm.canRequestOtp && !loading
        )
        }
    }
}

@Composable
private fun RoleOptionCard(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    KherjaCard(
        modifier = modifier.then(
            if (selected) Modifier.border(1.5.dp, RoyalBlue, RoundedCornerShape(12.dp))
            else Modifier
        ),
        onClick = onClick
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) RoyalBlue else Color.Gray,
                modifier = Modifier.size(24.dp)
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                label,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                color = if (selected) RoyalBlue else Color.Unspecified,
                style = MaterialTheme.typography.bodyMedium
            )
        }
    }
}

@Composable
private fun OtpVerificationScreen(vm: AuthViewModel, onSignedIn: (dz.kherja.app.data.model.User) -> Unit) {
    val otp by vm.otpCode.collectAsState()
    val otpLabel = stringResource(R.string.auth_otp_title)
    val error by vm.errorMessage.collectAsState()
    val loading by vm.isLoading.collectAsState()
    var resent by remember { mutableStateOf(false) }
    Column(
        modifier = Modifier.fillMaxSize().screenBackground(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Approved BU monogram logo (v1, user-confirmed 2026-11-30), above the car hero (§10).
        Image(
            painter = painterResource(R.drawable.bubu_logo_bu),
            contentDescription = null,
            modifier = Modifier.size(72.dp).padding(top = 16.dp)
        )
        BubuCarHero(modifier = Modifier.fillMaxWidth().height(220.dp))
        Column(
            modifier = Modifier.padding(24.dp).verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
        Text(
            otpLabel,
            fontSize = 22.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(vertical = 16.dp)
        )
        KherjaCard {
            Text(stringResource(R.string.auth_otp_prompt), textAlign = TextAlign.Center)
            OutlinedTextField(
                value = otp,
                onValueChange = vm::setOtpCode,
                label = { Text("••••••") },
                textStyle = TextStyle(
                    textAlign = TextAlign.Center,
                    fontSize = 20.sp,
                    letterSpacing = 4.sp
                ),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp)
                    .semantics { contentDescription = otpLabel }
            )
            // AuthService reports OTP failures as sentinels ("auth.otp.invalid" /
            // "auth.otp.expired") so the message is localised here; any other
            // error is shown as returned by the server.
            error?.let {
                ErrorChip(
                    when (it) {
                        "auth.otp.invalid" -> stringResource(R.string.auth_otp_invalid)
                        "auth.otp.expired" -> stringResource(R.string.auth_otp_expired)
                        else -> it
                    }
                )
            }
        }
        Spacer(modifier = Modifier.height(16.dp))
        KherjaPrimaryButton(
            text = stringResource(R.string.auth_otp_verify),
            onClick = { vm.verifyOtp(onSignedIn) },
            // The server requires exactly 6 digits; the button stays disabled
            // until the code is complete.
            enabled = otp.length == 6 && !loading
        )
        Spacer(modifier = Modifier.height(8.dp))
        // Resend (POST /auth/phone/send-otp again) + back to phone entry:
        // without these the OTP screen was a dead end when the code expired
        // (410) or the number was mistyped.
        TextButton(
            onClick = { vm.requestOtp { resent = true } },
            enabled = !loading
        ) {
            Text(stringResource(R.string.auth_otp_resend))
        }
        TextButton(onClick = { vm.backToPhone() }) {
            Text(stringResource(R.string.auth_otp_change_number))
        }
        if (resent) {
            Text(
                stringResource(R.string.auth_otp_resent),
                color = Color.Gray,
                style = MaterialTheme.typography.bodySmall
            )
        }
        }
    }
}

@Composable
private fun ProfileSetupScreen(vm: AuthViewModel, onSignedIn: (dz.kherja.app.data.model.User) -> Unit) {
    val name by vm.fullName.collectAsState()
    val error by vm.errorMessage.collectAsState()
    val loading by vm.isLoading.collectAsState()
    Column(
        modifier = Modifier.fillMaxSize().screenBackground(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Approved BU monogram logo (v1, user-confirmed 2026-11-30), above the car hero (§10).
        Image(
            painter = painterResource(R.drawable.bubu_logo_bu),
            contentDescription = null,
            modifier = Modifier.size(72.dp).padding(top = 16.dp)
        )
        BubuCarHero(modifier = Modifier.fillMaxWidth().height(220.dp))
        Column(
            modifier = Modifier.padding(24.dp).verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
        Text(
            stringResource(R.string.auth_profile_prompt),
            fontSize = 22.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(vertical = 16.dp)
        )
        KherjaCard {
            OutlinedTextField(
                value = name,
                onValueChange = vm::setFullName,
                label = { Text(stringResource(R.string.auth_profile_name)) },
                modifier = Modifier.fillMaxWidth()
            )
            error?.let {
                Spacer(modifier = Modifier.height(12.dp))
                ErrorChip(it)
            }
        }
        Spacer(modifier = Modifier.height(16.dp))
        KherjaPrimaryButton(
            text = stringResource(R.string.auth_profile_continue),
            onClick = { vm.completeProfile(onSignedIn) },
            enabled = name.isNotBlank() && !loading
        )
        }
    }
}
