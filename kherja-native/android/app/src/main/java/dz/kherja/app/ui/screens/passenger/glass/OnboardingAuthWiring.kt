package dz.kherja.app.ui.screens.passenger.glass

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.navigation.NavController
import dz.kherja.app.R
import dz.kherja.app.data.model.Language
import dz.kherja.app.data.model.UserRole
import dz.kherja.app.ui.glass.BubuTheme
import dz.kherja.app.ui.glass.BubuValidation
import dz.kherja.app.ui.navigation.AppState
import dz.kherja.app.ui.navigation.Routes
import dz.kherja.app.ui.viewmodel.AuthViewModel
import dz.kherja.app.ui.viewmodel.SettingsViewModel
import kotlinx.coroutines.delay

/** Pre-login stages: P01 splash → (first launch) P02 welcome → P03 intro → P04-P06 pages → P07 language → done. */
/** Auth step router (P08 login · P09 registration · P10 OTP · P11 profile · P12 permissions) on the EXISTING AuthViewModel. */
@Composable
fun AuthFlowGlass(appState: AppState, authVm: AuthViewModel, navController: NavController) {
    val step by authVm.step.collectAsState()
    val online by rememberOnline()
    var pendingUser by remember { mutableStateOf<dz.kherja.app.data.model.User?>(null) }
    val signInAndGo: (dz.kherja.app.data.model.User) -> Unit = { user ->
        appState.signIn(user)
        // Split apps (CONTRACTS_V2 §5): an account of the other role gets the polite "use the other app" screen.
        val target = when {
            !dz.kherja.app.AppFlavor.accepts(user.role) -> Routes.WRONG_APP
            user.role == UserRole.DRIVER -> Routes.DRIVER_ROLE
            else -> Routes.PASSENGER_HOME
        }
        navController.navigate(target) { popUpTo(Routes.AUTH_PHONE) { inclusive = true } }
    }
    val otpSignedIn: (dz.kherja.app.data.model.User) -> Unit = { user ->
        if (authVm.authMode == AuthViewModel.AuthMode.REGISTER) { pendingUser = user; authVm.goToLocationStep() } else signInAndGo(user)
    }
    val phone by authVm.phone.collectAsState()
    val name by authVm.fullName.collectAsState()
    val email by authVm.email.collectAsState()
    val gender by authVm.gender.collectAsState()
    val error by authVm.errorMessage.collectAsState()
    val loading by authVm.isLoading.collectAsState()
    val otp by authVm.otpCode.collectAsState()
    // The app decides the role: BUBU registers riders, BUBU Driver registers drivers (no role picker any more).
    val role = if (dz.kherja.app.AppFlavor.IS_DRIVER_APP) UserRole.DRIVER else UserRole.RIDER
    LaunchedEffect(role) { authVm.setRole(role) }
    var showErr by remember { mutableStateOf(false) }
    val otpInvalid = stringResource(R.string.auth_otp_invalid); val otpExpired = stringResource(R.string.auth_otp_expired)
    fun errText(e: String?) = when (e) { null -> null; "auth.otp.invalid" -> otpInvalid; "auth.otp.expired" -> otpExpired; else -> e }
    val caps by rememberContainer().capabilities.capabilities.collectAsState()
    // documented fictional testers (backend/server/tester.js): +213555010001 rider, +213555010002 driver
    val testerLocal = if (caps.testerMode) (if (dz.kherja.app.AppFlavor.IS_DRIVER_APP) "555010002" else "555010001") else null
    val toTerms = { navController.navigate(Routes.TERMS) }
    val toPrivacy = { navController.navigate(Routes.PRIVACY) }
    BubuTheme {
        when (step) {
            AuthViewModel.Step.PHONE -> LoginContent(
                LoginUiState(phone, showErr && !BubuValidation.phone(phone), loading, errText(error), !online, testerLocal),
                LoginActions(
                    onPhone = { authVm.setPhone(it); showErr = false },
                    onContinue = { if (BubuValidation.phone(phone)) authVm.requestOtp(purpose = "login") {} else showErr = true },
                    onCreateAccount = { showErr = false; authVm.goToCreateAccount() }, onTerms = { toTerms() }, onPrivacy = { toPrivacy() },
                    onTester = { testerLocal?.let { authVm.setPhone(it); showErr = false } },
                )
            )
            AuthViewModel.Step.CREATE_ACCOUNT -> RegisterContent(
                RegisterUiState(name, phone, email, role == UserRole.DRIVER, showRoleChoice = false, nameError = showErr && !BubuValidation.name(name), showErr && !BubuValidation.phone(phone), showErr && !BubuValidation.email(email), loading, errText(error), !online, gender = gender, showGender = !dz.kherja.app.AppFlavor.IS_DRIVER_APP),
                RegisterActions(
                    onGender = authVm::setGender,
                    onName = { authVm.setFullName(it); showErr = false }, onPhone = { authVm.setPhone(it); showErr = false }, onEmail = { authVm.setEmail(it); showErr = false },
                    onContinue = { if (BubuValidation.name(name) && BubuValidation.phone(phone) && BubuValidation.email(email)) authVm.requestOtp(purpose = "register") {} else showErr = true },
                    onLogin = { showErr = false; authVm.goToPhoneLogin() }, onTerms = { toTerms() }, onPrivacy = { toPrivacy() },
                )
            )
            AuthViewModel.Step.OTP -> {
                var resendSeconds by remember { mutableIntStateOf(30) }
                var cycle by remember { mutableIntStateOf(0) }
                LaunchedEffect(cycle) { resendSeconds = 30; while (resendSeconds > 0) { delay(1000); resendSeconds-- } }
                OtpContent(
                    OtpUiState(phone, otp, loading, resendSeconds, errText(error), false),
                    OtpActions(onCode = authVm::setOtpCode, onVerify = { authVm.verifyOtp(otpSignedIn) }, onResend = { authVm.requestOtp { cycle++ } }, onWrongNumber = { authVm.backToPhone() })
                )
            }
            AuthViewModel.Step.PROFILE_SETUP -> ProfileSetupContent(
                ProfileSetupUiState(name, email, showErr && !BubuValidation.name(name), showErr && !BubuValidation.email(email), loading, errText(error), gender, !dz.kherja.app.AppFlavor.IS_DRIVER_APP),
                ProfileSetupActions(
                    onGender = authVm::setGender,
                    onName = { authVm.setFullName(it); showErr = false }, onEmail = { authVm.setEmail(it); showErr = false },
                    onContinue = { if (BubuValidation.name(name) && BubuValidation.email(email)) authVm.completeProfile { u -> pendingUser = u; authVm.goToLocationStep() } else showErr = true }
                )
            )
            AuthViewModel.Step.LOCATION_ACCESS -> {
                var locGranted by remember { mutableStateOf(false) }
                var notifGranted by remember { mutableStateOf(false) }
                val locLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { r -> locGranted = r.values.any { it } }
                val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { notifGranted = it }
                PermissionsContent(
                    PermissionsUiState(locGranted, notifGranted),
                    PermissionsActions(
                        onLocation = { locLauncher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)) },
                        onNotifications = { if (Build.VERSION.SDK_INT >= 33) notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) else notifGranted = true },
                        onContinue = { pendingUser?.let(signInAndGo) }
                    )
                )
            }
        }
    }
}
