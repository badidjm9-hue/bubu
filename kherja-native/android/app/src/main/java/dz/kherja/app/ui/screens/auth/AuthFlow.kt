package dz.kherja.app.ui.screens.auth

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import dz.kherja.app.R
import dz.kherja.app.data.model.UserRole
import dz.kherja.app.ui.navigation.AppState
import dz.kherja.app.ui.navigation.Routes
import dz.kherja.app.ui.shared.KherjaButton
import dz.kherja.app.ui.theme.RoyalBlue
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

@Composable
private fun PhoneEntryScreen(vm: AuthViewModel) {
    val phone by vm.phone.collectAsState()
    val error by vm.errorMessage.collectAsState()
    val loading by vm.isLoading.collectAsState()
    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp).verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Image(
            painter = painterResource(R.drawable.bubu),
            contentDescription = "BUBU",
            contentScale = ContentScale.Crop,
            modifier = Modifier.height(140.dp)
        )
        Image(
            painter = painterResource(R.drawable.bubu_logo),
            contentDescription = "BUBU",
            modifier = Modifier.fillMaxWidth(0.65f)
        )
        Text(
            stringResource(R.string.auth_phone_prompt),
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(vertical = 16.dp)
        )
        OutlinedTextField(
            value = phone,
            onValueChange = vm::setPhone,
            label = { Text("+213 5XX XX XX XX") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
            modifier = Modifier.fillMaxWidth()
        )
        // Role selection (rider / driver) — the iOS app derives the role from
        // the created profile; Android asks up front so the right flow opens.
        Text(stringResource(R.string.auth_role), modifier = Modifier.padding(top = 16.dp))
        var role by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(UserRole.RIDER) }
        androidx.compose.foundation.layout.Row {
            androidx.compose.material3.FilterChip(
                selected = role == UserRole.RIDER,
                onClick = { role = UserRole.RIDER; vm.setRole(UserRole.RIDER) },
                label = { Text(stringResource(R.string.auth_role_rider)) },
                modifier = Modifier.padding(end = 8.dp)
            )
            androidx.compose.material3.FilterChip(
                selected = role == UserRole.DRIVER,
                onClick = { role = UserRole.DRIVER; vm.setRole(UserRole.DRIVER) },
                label = { Text(stringResource(R.string.auth_role_driver)) }
            )
        }
        error?.let { Text(it, color = androidx.compose.ui.graphics.Color.Red) }
        Spacer(modifier = Modifier.height(16.dp))
        KherjaButton(
            text = stringResource(R.string.auth_phone_send_otp),
            onClick = { vm.requestOtp {} },
            enabled = vm.canRequestOtp && !loading
        )
    }
}

@Composable
private fun OtpVerificationScreen(vm: AuthViewModel, onSignedIn: (dz.kherja.app.data.model.User) -> Unit) {
    val otp by vm.otpCode.collectAsState()
    val otpLabel = stringResource(R.string.auth_otp_title)
    val error by vm.errorMessage.collectAsState()
    val loading by vm.isLoading.collectAsState()
    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp).verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(stringResource(R.string.auth_otp_prompt), textAlign = TextAlign.Center)
        OutlinedTextField(
            value = otp,
            onValueChange = vm::setOtpCode,
            label = { Text("••••••") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp)
                .semantics { contentDescription = otpLabel }
        )
        // AuthService reports OTP failures as sentinels ("auth.otp.invalid" /
        // "auth.otp.expired") so the message is localised here; any other
        // error is shown as returned by the server.
        error?.let {
            Text(
                when (it) {
                    "auth.otp.invalid" -> stringResource(R.string.auth_otp_invalid)
                    "auth.otp.expired" -> stringResource(R.string.auth_otp_expired)
                    else -> it
                },
                color = androidx.compose.ui.graphics.Color.Red
            )
        }
        Spacer(modifier = Modifier.height(16.dp))
        KherjaButton(
            text = stringResource(R.string.auth_otp_verify),
            onClick = { vm.verifyOtp(onSignedIn) },
            // The server requires exactly 6 digits; the button stays disabled
            // until the code is complete.
            enabled = otp.length == 6 && !loading
        )
    }
}

@Composable
private fun ProfileSetupScreen(vm: AuthViewModel, onSignedIn: (dz.kherja.app.data.model.User) -> Unit) {
    val name by vm.fullName.collectAsState()
    val error by vm.errorMessage.collectAsState()
    val loading by vm.isLoading.collectAsState()
    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp).verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(stringResource(R.string.auth_profile_prompt))
        OutlinedTextField(
            value = name,
            onValueChange = vm::setFullName,
            label = { Text(stringResource(R.string.auth_profile_name)) },
            modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp)
        )
        error?.let { Text(it, color = androidx.compose.ui.graphics.Color.Red) }
        KherjaButton(
            text = stringResource(R.string.auth_profile_continue),
            onClick = { vm.completeProfile(onSignedIn) },
            enabled = name.isNotBlank() && !loading
        )
    }
}
